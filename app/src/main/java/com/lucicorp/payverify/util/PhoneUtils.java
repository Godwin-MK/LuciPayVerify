package com.lucicorp.payverify.util;

/** Normalises the masked phone format used by M-Pesa and LuciCorp. */
public final class PhoneUtils {
    private PhoneUtils() {
    }

    public static String normalizeMasked(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[\\s\\-()]+", "")
                .replace('X', '*')
                .replace('x', '*');
    }

    public static boolean sameMasked(String left, String right) {
        return normalizeMasked(left).equals(normalizeMasked(right));
    }
}
