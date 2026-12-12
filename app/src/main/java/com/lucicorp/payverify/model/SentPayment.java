package com.lucicorp.payverify.model;

import java.math.BigDecimal;

/**
 * An outgoing M-Pesa payment parsed from an SMS. Exactly one of
 * {@code recipientPhone} and {@code account} is set. Phone numbers are stored in
 * the canonical mask form; raw SMS text is not kept.
 */
public record SentPayment(String transactionId,
                          BigDecimal amount,
                          String recipientName,
                          String recipientPhone,
                          String account,
                          long transactionTimeMillis,
                          BigDecimal balance,
                          BigDecimal transactionCost,
                          String smsSender) {
}
