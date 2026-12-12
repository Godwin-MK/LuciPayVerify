package com.lucicorp.payverify.data;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Local SQLite schema. Only extracted payment fields are stored. */
public final class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "lucipay.db";
    private static final int DATABASE_VERSION = 4;

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE payments ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "transaction_id TEXT NOT NULL UNIQUE,"
                + "amount_cents INTEGER NOT NULL,"
                + "amount_text TEXT NOT NULL,"
                + "payer_name TEXT,"
                + "payer_phone_masked TEXT,"
                + "transaction_time_millis INTEGER NOT NULL,"
                + "balance_text TEXT,"
                + "sms_sender TEXT,"
                + "received_millis INTEGER NOT NULL,"
                + "match_status TEXT NOT NULL DEFAULT 'NOT_VERIFIED',"
                + "verification_reference TEXT,"
                + "verification_reason TEXT,"
                + "verified_millis INTEGER,"
                + "server_payment_id INTEGER,"
                + "direction TEXT NOT NULL DEFAULT 'IN',"
                + "account TEXT,"
                + "transaction_cost_text TEXT"
                + ")");
        db.execSQL("CREATE INDEX idx_payments_time ON payments(transaction_time_millis)");
        createExpectedTable(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            addColumnIfMissing(db, "payments", "match_status",
                    "TEXT NOT NULL DEFAULT 'NOT_VERIFIED'");
            addColumnIfMissing(db, "payments", "verification_reference", "TEXT");
            addColumnIfMissing(db, "payments", "verification_reason", "TEXT");
            addColumnIfMissing(db, "payments", "verified_millis", "INTEGER");
            addColumnIfMissing(db, "payments", "server_payment_id", "INTEGER");
            createExpectedTable(db);
        }
        if (oldVersion < 3) {
            addColumnIfMissing(
                    db, "expected_payments", "unsupported", "INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 4) {
            addColumnIfMissing(db, "payments", "direction", "TEXT NOT NULL DEFAULT 'IN'");
            addColumnIfMissing(db, "payments", "account", "TEXT");
            addColumnIfMissing(db, "payments", "transaction_cost_text", "TEXT");
        }
    }

    private static void createExpectedTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS expected_payments ("
                + "remote_id INTEGER PRIMARY KEY,"
                + "sale_id INTEGER,"
                + "sale_number TEXT,"
                + "reference TEXT NOT NULL,"
                + "amount_cents INTEGER NOT NULL,"
                + "payer_phone_masked TEXT NOT NULL,"
                + "method TEXT,"
                + "status TEXT,"
                + "synced_millis INTEGER NOT NULL,"
                + "unsupported INTEGER NOT NULL DEFAULT 0"
                + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_expected_amount "
                + "ON expected_payments(amount_cents)");
    }

    private static void addColumnIfMissing(SQLiteDatabase db,
                                           String table,
                                           String column,
                                           String definition) {
        if (hasColumn(db, table, column)) {
            return;
        }
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }

    private static boolean hasColumn(SQLiteDatabase db, String table, String column) {
        try (Cursor cursor = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            int nameIndex = cursor.getColumnIndex("name");
            while (cursor.moveToNext()) {
                if (column.equalsIgnoreCase(cursor.getString(nameIndex))) {
                    return true;
                }
            }
        }
        return false;
    }
}
