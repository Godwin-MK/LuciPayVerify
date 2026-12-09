package com.lucicorp.payverify.api;

import com.lucicorp.payverify.util.Money;

import org.json.JSONObject;

/** Expected payment row returned by GET /payments/expected. */
public final class ExpectedPayment {
    public final int remoteId;
    public final int saleId;
    public final String saleNumber;
    public final String reference;
    public final long amountCents;
    public final String amountText;
    public final String payerPhoneMasked;
    public final String method;
    public final String status;
    public final String outstandingAmountText;

    public ExpectedPayment(JSONObject json) {
        remoteId = json.optInt("id");
        saleId = json.optInt("sale_id", json.optInt("sale"));
        saleNumber = json.optString("sale_number", "");
        reference = json.optString("reference", "");
        String outstanding = json.optString("outstanding_amount", "");
        if (outstanding.isEmpty()) {
            outstanding = json.optString("expected_amount", "0.00");
        }
        outstandingAmountText = outstanding;
        amountCents = Money.toCents(outstanding);
        amountText = Money.fromCents(amountCents);
        payerPhoneMasked = json.optString("payer_phone_masked", "");
        method = json.optString("method", "");
        status = json.optString("status", "");
    }
}
