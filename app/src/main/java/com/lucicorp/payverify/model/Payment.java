package com.lucicorp.payverify.model;

import java.math.BigDecimal;

/**
 * Immutable value object produced by the SMS parser.
 * Only fields we intentionally persist are carried here; raw SMS text is not kept.
 */
public final class Payment {
    public final String transactionId;
    public final BigDecimal amount;
    public final String payerName;
    public final String payerPhoneMasked;
    public final long transactionTimeMillis;
    public final BigDecimal balance;
    public final String smsSender;

    public Payment(String transactionId,
                   BigDecimal amount,
                   String payerName,
                   String payerPhoneMasked,
                   long transactionTimeMillis,
                   BigDecimal balance,
                   String smsSender) {
        this.transactionId = transactionId;
        this.amount = amount;
        this.payerName = payerName;
        this.payerPhoneMasked = payerPhoneMasked;
        this.transactionTimeMillis = transactionTimeMillis;
        this.balance = balance;
        this.smsSender = smsSender;
    }
}
