package com.lucicorp.payverify.api;

import org.json.JSONObject;

/** Result returned by POST /payments/verify. */
public final class VerificationResult {

    private static final String REASON_UNSUPPORTED_METHOD = "UNSUPPORTED_PAYMENT_METHOD";

    public final boolean matched;
    public final boolean duplicate;
    public final String reason;
    public final String detail;
    public final String transactionId;
    public final int expectedPaymentId;
    public final int paymentId;
    public final String paymentReference;
    public final String paymentMethod;

    public VerificationResult(JSONObject json) {
        matched = "MATCHED".equalsIgnoreCase(json.optString("status", ""));
        duplicate = json.optBoolean("duplicate", false);
        reason = json.optString("reason", "");
        detail = json.optString("detail", "");
        transactionId = json.optString("transaction_id", "");
        expectedPaymentId = json.optInt("expected_payment_id");
        paymentId = json.optInt("payment_id");
        paymentReference = json.optString("payment_reference", "");
        paymentMethod = json.optString("payment_method", "");
    }

    public boolean isUnsupportedPaymentMethod() {
        return REASON_UNSUPPORTED_METHOD.equals(reason);
    }

    public String getDisplayReason() {
        if (!reason.isEmpty()) {
            return reason;
        }
        if (!detail.isEmpty()) {
            return detail;
        }
        return matched ? "MATCHED" : "MISMATCH";
    }
}
