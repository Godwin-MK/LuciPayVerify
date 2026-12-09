package com.lucicorp.payverify;

import com.lucicorp.payverify.model.Payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the M-Pesa "money received" SMS format.
 *
 * Example:
 * UKL8F4ML9O Confirmed.You have received Ksh1,500.00 from JANE  IRUNGU 0799***215
 * on 21/11/26 at 5:39 PM  New M-PESA balance is Ksh1,528.52. Invest ...
 */
public final class PaymentParser {

    private static final Pattern MPESA_RECEIVED = Pattern.compile(
            "^([A-Z0-9]{10})\\s+Confirmed\\.You have received Ksh([\\d,]+\\.\\d{2}) "
                    + "from (.+?) (\\d{4}\\*{3}\\d{3}) on (\\d{2}/\\d{2}/\\d{2}) "
                    + "at (\\d{1,2}:\\d{2} [AP]M)\\s+New M-PESA balance is "
                    + "Ksh([\\d,]+\\.\\d{2})\\.",
            Pattern.CASE_INSENSITIVE);

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yy", Locale.US);
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    private PaymentParser() {
    }

    /**
     * @return a {@link Payment}, or {@code null} if the body is not a recognised
     *         M-Pesa money-received message.
     */
    public static Payment parse(String smsSender, String body) {
        if (body == null || body.trim().isEmpty()) {
            return null;
        }

        // Collapse the irregular double spaces used in names and between sentences.
        String normalised = body.trim().replaceAll("\\s+", " ");
        Matcher matcher = MPESA_RECEIVED.matcher(normalised);
        // The SMS continues with a promotional tail after the balance, so match
        // the payment prefix rather than requiring the whole body to match.
        if (!matcher.find()) {
            return null;
        }

        try {
            String transactionId = matcher.group(1).toUpperCase(Locale.US);
            BigDecimal amount = money(matcher.group(2));
            String payerName = matcher.group(3).trim();
            String payerPhoneMasked = matcher.group(4);
            LocalDate date = LocalDate.parse(matcher.group(5), DATE_FORMAT);
            LocalTime time = LocalTime.parse(matcher.group(6), TIME_FORMAT);
            BigDecimal balance = money(matcher.group(7));

            LocalDateTime dateTime = LocalDateTime.of(date, time);
            long epochMillis = dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();

            return new Payment(transactionId, amount, payerName, payerPhoneMasked,
                    epochMillis, balance, smsSender);
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value.replace(",", ""));
    }
}
