package com.lucicorp.payverify.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.lucicorp.payverify.api.ExpectedPayment;
import com.lucicorp.payverify.model.Payment;
import com.lucicorp.payverify.util.Money;
import com.lucicorp.payverify.util.PhoneUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Single entry point for persistence. Uses plain SQLite so no annotation
 * processor or generated code is required. UI helpers are asynchronous; the
 * explicit sync helpers are synchronous and must be called off the main thread.
 */
public final class PaymentRepository {

    public interface LoadCallback {
        void onLoaded(List<PaymentEntity> payments);
    }

    private static volatile PaymentRepository INSTANCE;

    private final DatabaseHelper dbHelper;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private PaymentRepository(Context context) {
        this.dbHelper = new DatabaseHelper(context.getApplicationContext());
    }

    public static PaymentRepository get(Context context) {
        if (INSTANCE == null) {
            synchronized (PaymentRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new PaymentRepository(context);
                }
            }
        }
        return INSTANCE;
    }

    public void insert(Payment payment) {
        executor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put("transaction_id", payment.transactionId);
            values.put("amount_cents", Money.toCents(payment.amount));
            values.put("amount_text", payment.amount == null ? "" : payment.amount.toPlainString());
            values.put("payer_name", payment.payerName);
            values.put("payer_phone_masked", payment.payerPhoneMasked);
            values.put("transaction_time_millis", payment.transactionTimeMillis);
            values.put("balance_text", payment.balance == null ? "" : payment.balance.toPlainString());
            values.put("sms_sender", payment.smsSender);
            values.put("received_millis", System.currentTimeMillis());
            values.put("match_status", PaymentEntity.MATCH_NOT_VERIFIED);
            db.insertWithOnConflict("payments", null, values, SQLiteDatabase.CONFLICT_IGNORE);
        });
    }

    public void loadAll(LoadCallback callback) {
        executor.execute(() -> callback.onLoaded(loadAllRows()));
    }

    public synchronized List<PaymentEntity> loadAllRows() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<PaymentEntity> rows = new ArrayList<>();
        try (Cursor cursor = db.rawQuery(
                "SELECT * FROM payments ORDER BY transaction_time_millis DESC", null)) {
            while (cursor.moveToNext()) {
                rows.add(map(cursor));
            }
        }
        return rows;
    }

    public synchronized List<PaymentEntity> loadPendingForSync() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<PaymentEntity> rows = new ArrayList<>();
        try (Cursor cursor = db.rawQuery(
                "SELECT * FROM payments WHERE match_status NOT IN (?, ?) "
                        + "ORDER BY received_millis ASC",
                new String[]{PaymentEntity.MATCH_MATCHED, PaymentEntity.MATCH_UNSUPPORTED})) {
            while (cursor.moveToNext()) {
                rows.add(map(cursor));
            }
        }
        return rows;
    }

    public synchronized void replaceExpected(List<ExpectedPayment> rows) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        Set<Integer> terminalIds = loadTerminalExpectedIds(db);
        db.beginTransaction();
        try {
            db.delete("expected_payments", null, null);
            for (ExpectedPayment row : rows) {
                ContentValues values = new ContentValues();
                values.put("remote_id", row.remoteId);
                values.put("sale_id", row.saleId);
                values.put("sale_number", row.saleNumber);
                values.put("reference", row.reference);
                values.put("amount_cents", row.amountCents);
                values.put("payer_phone_masked", PhoneUtils.normalizeMasked(row.payerPhoneMasked));
                values.put("method", row.method);
                values.put("status", row.status);
                values.put("synced_millis", System.currentTimeMillis());
                values.put("unsupported", terminalIds.contains(row.remoteId) ? 1 : 0);
                db.insertWithOnConflict(
                        "expected_payments", null, values, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static Set<Integer> loadTerminalExpectedIds(SQLiteDatabase db) {
        Set<Integer> ids = new HashSet<>();
        try (Cursor cursor = db.rawQuery(
                "SELECT remote_id FROM expected_payments WHERE unsupported = 1", null)) {
            int index = cursor.getColumnIndexOrThrow("remote_id");
            while (cursor.moveToNext()) {
                ids.add(cursor.getInt(index));
            }
        }
        return ids;
    }

    public synchronized List<ExpectedPaymentEntity> findExpectedCandidates(PaymentEntity payment) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<ExpectedPaymentEntity> result = new ArrayList<>();
        try (Cursor cursor = db.rawQuery(
                "SELECT * FROM expected_payments WHERE status = ? AND amount_cents = ? "
                        + "AND unsupported = 0",
                new String[]{"PENDING", String.valueOf(payment.amountCents)})) {
            while (cursor.moveToNext()) {
                ExpectedPaymentEntity row = mapExpected(cursor);
                if (PhoneUtils.sameMasked(row.payerPhoneMasked, payment.payerPhoneMasked)) {
                    result.add(row);
                }
            }
        }
        return result;
    }

    public synchronized void updateVerification(long paymentId,
                                                String status,
                                                String reference,
                                                String reason,
                                                long serverPaymentId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("match_status", status);
        values.put("verification_reference", reference);
        values.put("verification_reason", reason);
        values.put("verified_millis", System.currentTimeMillis());
        values.put("server_payment_id", serverPaymentId);
        db.update("payments", values, "id = ?", new String[]{String.valueOf(paymentId)});
    }

    public synchronized void markAllPendingFailed(String reason) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("match_status", PaymentEntity.MATCH_FAILED);
        values.put("verification_reason", reason == null ? "Sync failed" : reason);
        db.update("payments", values, "match_status NOT IN (?, ?)",
                new String[]{PaymentEntity.MATCH_MATCHED, PaymentEntity.MATCH_UNSUPPORTED});
    }

    public synchronized void markExpectedUnsupported(int remoteId) {
        if (remoteId <= 0) {
            return;
        }
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("unsupported", 1);
        db.update("expected_payments", values, "remote_id = ?",
                new String[]{String.valueOf(remoteId)});
    }

    public synchronized void markExpectedMatched(int remoteId) {
        if (remoteId <= 0) {
            return;
        }
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("status", "MATCHED");
        db.update("expected_payments", values, "remote_id = ?",
                new String[]{String.valueOf(remoteId)});
    }

    private static PaymentEntity map(Cursor cursor) {
        PaymentEntity entity = new PaymentEntity();
        entity.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        entity.transactionId = cursor.getString(cursor.getColumnIndexOrThrow("transaction_id"));
        entity.amountCents = cursor.getLong(cursor.getColumnIndexOrThrow("amount_cents"));
        entity.amountText = cursor.getString(cursor.getColumnIndexOrThrow("amount_text"));
        entity.payerName = cursor.getString(cursor.getColumnIndexOrThrow("payer_name"));
        entity.payerPhoneMasked = cursor.getString(cursor.getColumnIndexOrThrow("payer_phone_masked"));
        entity.transactionTimeMillis =
                cursor.getLong(cursor.getColumnIndexOrThrow("transaction_time_millis"));
        entity.balanceText = cursor.getString(cursor.getColumnIndexOrThrow("balance_text"));
        entity.smsSender = cursor.getString(cursor.getColumnIndexOrThrow("sms_sender"));
        entity.receivedMillis = cursor.getLong(cursor.getColumnIndexOrThrow("received_millis"));
        entity.matchStatus = value(cursor, "match_status", PaymentEntity.MATCH_NOT_VERIFIED);
        entity.verificationReference = value(cursor, "verification_reference", "");
        entity.verificationReason = value(cursor, "verification_reason", "");
        entity.verifiedMillis = cursor.getLong(cursor.getColumnIndexOrThrow("verified_millis"));
        entity.serverPaymentId = cursor.getLong(cursor.getColumnIndexOrThrow("server_payment_id"));
        return entity;
    }

    private static ExpectedPaymentEntity mapExpected(Cursor cursor) {
        ExpectedPaymentEntity entity = new ExpectedPaymentEntity();
        entity.remoteId = cursor.getInt(cursor.getColumnIndexOrThrow("remote_id"));
        entity.saleId = cursor.getInt(cursor.getColumnIndexOrThrow("sale_id"));
        entity.saleNumber = value(cursor, "sale_number", "");
        entity.reference = value(cursor, "reference", "");
        entity.amountCents = cursor.getLong(cursor.getColumnIndexOrThrow("amount_cents"));
        entity.payerPhoneMasked = value(cursor, "payer_phone_masked", "");
        entity.method = value(cursor, "method", "");
        entity.status = value(cursor, "status", "");
        entity.syncedMillis = cursor.getLong(cursor.getColumnIndexOrThrow("synced_millis"));
        return entity;
    }

    private static String value(Cursor cursor, String column, String fallback) {
        int index = cursor.getColumnIndex(column);
        if (index < 0) {
            return fallback;
        }
        String value = cursor.getString(index);
        return value == null ? fallback : value;
    }
}
