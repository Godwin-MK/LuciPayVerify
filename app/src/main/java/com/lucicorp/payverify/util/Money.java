package com.lucicorp.payverify.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money helpers shared by the API client and local store. */
public final class Money {
    private Money() {
    }

    public static long toCents(BigDecimal amount) {
        if (amount == null) {
            return 0L;
        }
        return amount.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }

    public static long toCents(String amount) {
        if (amount == null || amount.trim().isEmpty()) {
            return 0L;
        }
        return toCents(new BigDecimal(amount.trim()));
    }

    public static String fromCents(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }
}
