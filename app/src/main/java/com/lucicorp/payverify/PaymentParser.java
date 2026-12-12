package com.lucicorp.payverify;

import com.lucicorp.payverify.model.Payment;
import com.lucicorp.payverify.model.SentPayment;
import com.lucicorp.payverify.util.PhoneUtils;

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
 * Classifies and parses M-Pesa transaction SMS from the trusted sender.
 *
 * <p>Supported formats (see PaymentParserTest for samples):
 * <ol>
 *   <li>incoming: {@code You have received Ksh.. from NAME PHONE on ..}</li>
 *   <li>outgoing to an account: {@code Ksh.. sent to NAME for account ACCOUNT on ..}</li>
 *   <li>outgoing to a phone: {@code Ksh.. sent to NAME PHONE on ..}</li>
 * </ol>
 * The account pattern is tried before the phone pattern so that a 12-digit account
 * is never mistaken for a recipient phone. Phone numbers are stored in the
 * canonical mask form (see {@link PhoneUtils#canonicalMask}).
 */
public final class PaymentParser {

    /** Sender ID of genuine M-Pesa messages. */
    static final String EXPECTED_SENDER = "MPESA";
    private static final int MAX_BODY_LENGTH = 1000;
    private static final ZoneId EAT = ZoneId.of("Africa/Nairobi");

    private static final String ID = "([A-Z0-9]{10})";
    private static final String CONFIRMED = " (?i:confirmed)\\.\\s*";
    private static final String AMT = "((?:\\d{1,3}(?:,\\d{3})+|\\d+)\\.\\d{2})";
    private static final String PHONE = "(\\d{4}\\*{3}\\d{3}|0[17]\\d{8}|[17]\\d{8}|254[17]\\d{8})";
    private static final String DATE = "(\\d{2}/\\d{2}/\\d{2})";
    private static final String TIME = "(\\d{1,2}:\\d{2} [AP]M)";
    private static final String TAIL = " on " + DATE + " at " + TIME
            + "\\.? New M-PESA balance is Ksh" + AMT + "\\.";
    private static final String COST = "(?: Transaction cost, Ksh" + AMT + "\\.)?";

    /** A transaction confirmation: 10-character ID then "Confirmed" (any case). */
    private static final Pattern TRANSACTION_START =
            Pattern.compile("^" + ID + " (?i:confirmed)\\b");

    // groups: 1 id, 2 amount, 3 payer, 4 phone, 5 date, 6 time, 7 balance
    private static final Pattern INCOMING = Pattern.compile(
            "^" + ID + CONFIRMED + "You have received Ksh" + AMT
                    + " from (.+?) " + PHONE + TAIL);

    // groups: 1 id, 2 amount, 3 recipient, 4 account, 5 date, 6 time, 7 balance, 8 cost
    private static final Pattern OUTGOING_ACCOUNT = Pattern.compile(
            "^" + ID + CONFIRMED + "Ksh" + AMT + " sent to (.+?) for account (.+?)"
                    + TAIL + COST);

    // groups: 1 id, 2 amount, 3 recipient, 4 phone, 5 date, 6 time, 7 balance, 8 cost
    private static final Pattern OUTGOING_PHONE = Pattern.compile(
            "^" + ID + CONFIRMED + "Ksh" + AMT + " sent to (.+?) " + PHONE
                    + TAIL + COST);

    private static final Pattern FIRST_AMOUNT = Pattern.compile("Ksh" + AMT);
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u00A0]+");

    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/uu h:mm a", Locale.US)
                    .withResolverStyle(ResolverStyle.STRICT);

    private PaymentParser() {
    }

    /**
     * Classifies an SMS.
     *
     * @return {@code null} if the sender is not M-Pesa or the body is not a transaction
     *         confirmation; otherwise an INCOMING, OUTGOING or UNRECOGNISED result.
     */
    public static ParsedSms parseMessage(String smsSender, String body) {
        String text = normalise(smsSender, body);
        if (text == null) {
            return null;
        }
        Matcher start = TRANSACTION_START.matcher(text);
        if (!start.lookingAt()) {
            return null;
        }

        Payment incoming = matchIncoming(text, smsSender);
        if (incoming != null) {
            return ParsedSms.incoming(incoming);
        }
        SentPayment outgoing = matchOutgoing(text, smsSender);
        if (outgoing != null) {
            return ParsedSms.outgoing(outgoing);
        }
        return ParsedSms.unrecognised(start.group(1), firstAmount(text), smsSender);
    }

    /** Convenience: the incoming payment, or null for anything else. */
    public static Payment parse(String smsSender, String body) {
        ParsedSms parsed = parseMessage(smsSender, body);
        return parsed != null && parsed.kind == ParsedSms.Kind.INCOMING ? parsed.incoming : null;
    }

    /** Convenience: the outgoing payment, or null for anything else. */
    public static SentPayment parseSent(String smsSender, String body) {
        ParsedSms parsed = parseMessage(smsSender, body);
        return parsed != null && parsed.kind == ParsedSms.Kind.OUTGOING ? parsed.outgoing : null;
    }

    private static Payment matchIncoming(String text, String smsSender) {
        Matcher m = INCOMING.matcher(text);
        if (!m.lookingAt()) {
            return null;
        }
        try {
            BigDecimal amount = money(m.group(2));
            if (amount.signum() <= 0) {
                return null;
            }
            return new Payment(m.group(1), amount, m.group(3).trim(),
                    PhoneUtils.canonicalMask(m.group(4)),
                    epochMillis(m.group(5), m.group(6)), money(m.group(7)), smsSender);
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        }
    }

    private static SentPayment matchOutgoing(String text, String smsSender) {
        Matcher account = OUTGOING_ACCOUNT.matcher(text);
        if (account.lookingAt()) {
            String target = account.group(4).trim();
            if (PhoneUtils.isKenyanMobile(target)) {
                target = PhoneUtils.canonicalMask(target);
            }
            return buildOutgoing(account, null, target, smsSender);
        }
        Matcher phone = OUTGOING_PHONE.matcher(text);
        if (phone.lookingAt()) {
            return buildOutgoing(phone, PhoneUtils.canonicalMask(phone.group(4)), null, smsSender);
        }
        return null;
    }

    private static SentPayment buildOutgoing(Matcher m, String recipientPhone, String account,
                                             String smsSender) {
        try {
            BigDecimal amount = money(m.group(2));
            if (amount.signum() <= 0) {
                return null;
            }
            BigDecimal cost = m.group(8) == null ? null : money(m.group(8));
            return new SentPayment(m.group(1), amount, m.group(3).trim(), recipientPhone, account,
                    epochMillis(m.group(5), m.group(6)), money(m.group(7)), cost, smsSender);
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal firstAmount(String text) {
        Matcher m = FIRST_AMOUNT.matcher(text);
        if (!m.find()) {
            return null;
        }
        try {
            return money(m.group(1));
        } catch (NumberFormatException e) {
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
