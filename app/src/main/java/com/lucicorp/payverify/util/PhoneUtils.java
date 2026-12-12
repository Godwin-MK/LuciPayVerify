package com.lucicorp.payverify.util;

import java.util.regex.Pattern;

/**
 * Normalises the phone formats used by M-Pesa, Airtel and LuciCorp.
 *
 * <p>The canonical form is the M-Pesa mask {@code 0788***805}: four leading digits,
 * {@code ***}, three trailing digits. LuciCorp compares masked phones as plain
 * strings, so the cashier must enter this form at the till and the app must send it.
 */
public final class PhoneUtils {

    private static final Pattern MASKED = Pattern.compile("\\d{4}\\*{3}\\d{3}");
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern LOCAL_MOBILE = Pattern.compile("0[17]\\d{8}");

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

    /**
     * Converts any supported phone form to the canonical mask.
     * <ul>
     *   <li>{@code 0799***215} (already masked) is returned unchanged</li>
     *   <li>{@code 0788348805}, {@code 788348805}, {@code 254788348805} and
     *       {@code +254788348805} become {@code 0788***805}</li>
     * </ul>
     * Any other value is returned normalised but otherwise unchanged.
     */
    public static String canonicalMask(String value) {
        String compact = stripPlus(normalizeMasked(value));
        if (MASKED.matcher(compact).matches()) {
            return compact;
        }
        String local = toLocalMobile(compact);
        if (local == null) {
            return compact;
        }
        return local.substring(0, 4) + "***" + local.substring(7);
    }

    /** True if the value is a full Kenyan mobile number (not already masked). */
    public static boolean isKenyanMobile(String value) {
        return toLocalMobile(stripPlus(normalizeMasked(value))) != null;
    }

    public static boolean sameMasked(String left, String right) {
        String a = canonicalMask(left);
        String b = canonicalMask(right);
        return !a.isEmpty() && a.equals(b);
    }

    private static String stripPlus(String value) {
        return value.startsWith("+") ? value.substring(1) : value;
    }

    private static String toLocalMobile(String digits) {
        if (!DIGITS.matcher(digits).matches()) {
            return null;
        }
        String local;
        if (digits.length() == 12 && digits.startsWith("254")) {
            local = "0" + digits.substring(3);
        } else if (digits.length() == 10) {
            local = digits;
        } else if (digits.length() == 9) {
            local = "0" + digits;
        } else {
            return null;
        }
        return LOCAL_MOBILE.matcher(local).matches() ? local : null;
    }
}
