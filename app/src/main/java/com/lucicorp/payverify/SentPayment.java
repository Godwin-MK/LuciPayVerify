package com.lucicorp.payverify;

import java.math.BigDecimal;

public record SentPayment(String transactionId, BigDecimal amount, String recipientName,
                          String recipientPhone, long epochMillis, BigDecimal balance,
                          BigDecimal transactionCost, String smsSender) {
}
