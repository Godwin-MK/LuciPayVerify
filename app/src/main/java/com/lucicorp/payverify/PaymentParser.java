package com.lucicorp.payverify;

import com.lucicorp.payverify.model.Payment;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses M-Pesa person-to-person SMS confirmations ("received" and "sent").
 * Both methods return {@code null} when the message is not a recognised,
 * trusted, well-formed confirmation.
 */
public final class PaymentParser {

    /** Sender ID of genuine M-Pesa messages. Adjust if your SMS source reports it differently. */
    static final String EXPECTED_SENDER = "MPESA";
    private static final int MAX_BODY_LENGTH = 1000;
    private static final ZoneId EAT = ZoneId.of("Africa/Nairobi");

    private static final String ID = "([A-Z0-9]{10})";
    private static final String AMT = "((?:\\d{1,3}(?:,\\d{3})+|\\d+)\\.\\d{2})";
    private static final String PHONE = "(\\d{4}\\*{3}\\d{3}|\\d{9,12})";
    private static final String DATE = "(\\d{2}/\\d{2}/\\d{2})";
    private static final String TIME = "(\\d{1,2}:\\d{2} [AP]M)";
    private static final String TAIL = " on " + DATE + " at " + TIME
            + "\\.? New M-PESA balance is Ksh" + AMT + "\\.";

    // groups: 1 id, 2 amount, 3 payer, 4 phone, 5 date, 6 time, 7 balance
    private static final Pattern RECEIVED = Pattern.compile(
            "^" + ID + " Confirmed\\.\\s*You have received Ksh" + AMT
                    + " from (.+?) " + PHONE + TAIL);

    // groups: 1 id, 2 amount, 3 recipient, 4 phone, 5 date, 6 time, 7 balance, 8 cost (optional)
    private static final Pattern SENT = Pattern.compile(
            "^" + ID + " Confirmed\\.\\s*Ksh" + AMT + " sent to (.+?) " + PHONE + TAIL
                    + "(?: Transaction cost, Ksh" + AMT + "\\.)?");

    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u00A0]+");

    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/uu h:mm a", Locale.US)
                    .withResolverStyle(ResolverStyle.STRICT);

    private PaymentParser() {
    }

    public static Payment parse(String smsSender, String body) {
        String text = normalise(smsSender, body);
        if (text == null) {
            return null;
        }
        Matcher m = RECEIVED.matcher(text);
        if (!m.lookingAt()) {
            return null;
        }
        try {
            BigDecimal amount = money(m.group(2));
            if (amount.signum() <= 0) {
                return null;
            }
            return new Payment(m.group(1), amount, m.group(3), m.group(4),
                    epochMillis(m.group(5), m.group(6)), money(m.group(7)), smsSender);
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        }
    }

    public static SentPayment parseSent(String smsSender, String body) {
        String text = normalise(smsSender, body);
        if (text == null) {
            return null;
        }
        Matcher m = SENT.matcher(text);
        if (!m.lookingAt()) {
            return null;
        }
        try {
            BigDecimal amount = money(m.group(2));
            if (amount.signum() <= 0) {
                return null;
            }
            BigDecimal cost = m.group(8) == null ? null : money(m.group(8));
            return new SentPayment(m.group(1), amount, m.group(3), m.group(4),
                    epochMillis(m.group(5), m.group(6)), money(m.group(7)), cost, smsSender);
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        }
    }

    /** Returns the whitespace-normalised body, or null if the sender or body is unacceptable. */
    private static String normalise(String smsSender, String body) {
        if (smsSender == null || !EXPECTED_SENDER.equalsIgnoreCase(smsSender.trim())) {
            return null;
        }
        if (body == null || body.length() > MAX_BODY_LENGTH) {
            return null;
        }
        String text = WHITESPACE.matcher(body).replaceAll(" ").trim();
        return text.isEmpty() ? null : text;
    }

    private static long epochMillis(String date, String time) {
        return LocalDateTime.parse(date + " " + time, DATE_TIME_FORMAT)
                .atZone(EAT).toInstant().toEpochMilli();
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value.replace(",", ""));
    }
}
