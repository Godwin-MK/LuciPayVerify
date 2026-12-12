package com.lucicorp.payverify.sync;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.lucicorp.payverify.R;
import com.lucicorp.payverify.api.ApiException;
import com.lucicorp.payverify.api.ExpectedPayment;
import com.lucicorp.payverify.api.LuciCorpApi;
import com.lucicorp.payverify.api.SettingsStore;
import com.lucicorp.payverify.api.VerificationResult;
import com.lucicorp.payverify.data.ExpectedPaymentEntity;
import com.lucicorp.payverify.data.PaymentEntity;
import com.lucicorp.payverify.data.PaymentRepository;
import com.lucicorp.payverify.util.Money;
import com.lucicorp.payverify.util.PhoneUtils;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Fetches expected payments and verifies captured SMS payments with LuciCorp. */
public final class SyncManager {

    public static final String ACTION_SYNC_STATUS =
            "com.lucicorp.payverify.SYNC_STATUS";
    public static final String EXTRA_STATUS = "status";

    private static final String TAG = "LuciPaySync";
    private static volatile SyncManager INSTANCE;

    private final Context app;
    private final SettingsStore settings;
    private final PaymentRepository repository;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private ScheduledExecutorService scheduler;
    private boolean started;

    private SyncManager(Context context) {
        app = context.getApplicationContext();
        settings = new SettingsStore(app);
        repository = PaymentRepository.get(app);
    }

    public static SyncManager get(Context context) {
        if (INSTANCE == null) {
            synchronized (SyncManager.class) {
                if (INSTANCE == null) {
                    INSTANCE = new SyncManager(context);
                }
            }
        }
        return INSTANCE;
    }

    public synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        createScheduler();
    }

    public synchronized void restart() {
        shutdownScheduler();
        started = true;
        createScheduler();
    }

    public synchronized void stop() {
        started = false;
        shutdownScheduler();
    }

    public void trigger() {
        ScheduledExecutorService current = scheduler;
        if (current == null || current.isShutdown()) {
            start();
            return;
        }
        current.execute(this::safeSync);
    }

    /** Trigger after a short delay so an async payment insert can finish first. */
    public void triggerAfterDelay(long millis) {
        ScheduledExecutorService current = scheduler;
        if (current == null || current.isShutdown()) {
            start();
            current = scheduler;
        }
        if (current != null && !current.isShutdown()) {
            current.schedule(this::safeSync, millis, TimeUnit.MILLISECONDS);
        }
    }

    public String currentStatus() {
        return settings.getLastSyncStatus();
    }

    private void createScheduler() {
        scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleWithFixedDelay(
                this::safeSync, 0, settings.getSyncMinutes(), TimeUnit.MINUTES);
    }

    private void shutdownScheduler() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    private void safeSync() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        publish(app.getString(R.string.sync_running));
        try {
            if (!settings.isConfigured()) {
                publish(app.getString(R.string.sync_idle));
                return;
            }
            publish(runSync());
        } catch (Exception exc) {
            Log.w(TAG, "Sync failed", exc);
            String message = exc.getMessage() == null ? exc.getClass().getSimpleName() : exc.getMessage();
            repository.markAllPendingFailed(message);
            publish(app.getString(R.string.sync_error, message));
        } finally {
            running.set(false);
        }
    }

    private String runSync() throws ApiException {
        LuciCorpApi api = new LuciCorpApi(settings);
        List<ExpectedPayment> expected = api.getExpectedPayments();
        repository.replaceExpected(expected);

        int checked = 0;
        int matched = 0;
        int mismatched = 0;
        int unsupported = 0;

        for (PaymentEntity payment : repository.loadPendingForSync()) {
            checked++;
            List<ExpectedPaymentEntity> candidates = repository.findExpectedCandidates(payment);
            if (candidates.isEmpty()) {
                repository.updateVerification(
                        payment.id,
                        PaymentEntity.MATCH_NO_EXPECTED,
                        "",
                        "No pending expected payment matched this amount and phone",
                        0L);
                mismatched++;
                continue;
            }

            boolean matchedThisPayment = false;
            boolean terminal = false;
            String lastReason = "No candidate accepted the payment";
            for (ExpectedPaymentEntity candidate : candidates) {
                try {
                    // The expected row carries the live outstanding balance; that
                    // is the amount the verification endpoint expects.
                    String amount = Money.fromCents(candidate.amountCents);
                    VerificationResult result = api.verify(
                            payment.transactionId,
                            amount,
                            // LuciCorp compares masked phones as strings, so always
                            // send the canonical form (e.g. 0788***805).
                            PhoneUtils.canonicalMask(payment.payerPhoneMasked),
                            candidate.reference);
                    if (result.matched) {
                        repository.updateVerification(
                                payment.id,
                                PaymentEntity.MATCH_MATCHED,
                                candidate.reference,
                                result.getDisplayReason(),
                                result.paymentId);
                        repository.markExpectedMatched(candidate.remoteId);
                        matchedThisPayment = true;
                        matched++;
                        break;
                    }
                    lastReason = result.getDisplayReason();
                    if (result.isUnsupportedPaymentMethod()) {
                        // Terminal for this expected payment: remember it so
                        // later syncs never offer it as a candidate again.
                        repository.markExpectedUnsupported(candidate.remoteId);
                        repository.updateVerification(
                                payment.id,
                                PaymentEntity.MATCH_UNSUPPORTED,
                                "",
                                lastReason,
                                0L);
                        terminal = true;
                        unsupported++;
                        break;
                    }
                } catch (ApiException exc) {
                    if (exc.statusCode == 401) {
                        throw exc;
                    }
                    lastReason = exc.getMessage() == null ? "Verification failed" : exc.getMessage();
                }
            }

            if (!matchedThisPayment && !terminal) {
                repository.updateVerification(
                        payment.id,
                        PaymentEntity.MATCH_MISMATCH,
                        "",
                        lastReason,
                        0L);
                mismatched++;
            }
        }

        String summary = String.format(Locale.getDefault(),
                "%d expected, %d checked, %d matched, %d mismatch, %d unsupported, "
                        + "%d unrecognised",
                expected.size(), checked, matched, mismatched, unsupported,
                repository.countUnrecognised());
        return app.getString(R.string.sync_success, summary);
    }

    private void publish(String status) {
        settings.setLastSyncStatus(status);
        settings.setLastSyncMillis(System.currentTimeMillis());
        Intent intent = new Intent(ACTION_SYNC_STATUS).putExtra(EXTRA_STATUS, status);
        LocalBroadcastManager.getInstance(app).sendBroadcast(intent);
    }
}
