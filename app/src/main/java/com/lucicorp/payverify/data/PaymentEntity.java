package com.lucicorp.payverify.data;

/**
 * Plain Java representation of one captured payment row.
 */
public class PaymentEntity {
    public static final String MATCH_NOT_VERIFIED = "NOT_VERIFIED";
    public static final String MATCH_MATCHED = "MATCHED";
    public static final String MATCH_MISMATCH = "MISMATCH";
    public static final String MATCH_NO_EXPECTED = "NO_EXPECTED";
    public static final String MATCH_FAILED = "FAILED";
    public static final String MATCH_UNSUPPORTED = "UNSUPPORTED";

    public long id;
    public String transactionId;
    public long amountCents;
    public String amountText;
    public String payerName;
    public String payerPhoneMasked;
    public long transactionTimeMillis;
    public String balanceText;
    public String smsSender;
    public long receivedMillis;
    public String matchStatus;
    public String verificationReference;
    public String verificationReason;
    public long verifiedMillis;
    public long serverPaymentId;
}
