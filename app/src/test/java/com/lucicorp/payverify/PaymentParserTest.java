package com.lucicorp.payverify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import com.lucicorp.payverify.model.Payment;
import com.lucicorp.payverify.model.SentPayment;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.TimeZone;

public class PaymentParserTest {

    private static final String SENDER = "MPESA";

    // Incoming, masked phone, no space after "Confirmed.", double spaces, promo tail.
    private static final String IN_MASKED_1 =
            "UKL8F4ML9O Confirmed.You have received Ksh1,500.00 from JANE  IRUNGU 0799***215 "
                    + "on 21/11/26 at 5:39 PM  New M-PESA balance is Ksh1,528.52. "
                    + "Invest & earn daily interest with ZIIDI on https://saf.cx/cF6ir";

    private static final String IN_MASKED_2 =
            "UKMAY2UXRM Confirmed.You have received Ksh60.00 from JEFFERSON  ISHERIA 0707***111 "
                    + "on 22/11/26 at 2:31 PM  New M-PESA balance is Ksh301.52. "
                    + "Invest & earn daily interest with ZIIDI on https://saf.cx/cF6ir";

    // Incoming from Airtel: space after "Confirmed.", unmasked 9-digit phone.
    private static final String IN_AIRTEL =
            "ULC7N5QEWX Confirmed. You have received Ksh10.00 from AIRTEL MONEY - JOHN DOE "
                    + "788000111 on 12/12/26 at 2:34 AM New M-PESA balance is Ksh433.52.  "
                    + "Buy goods with M-PESA.";

    // Outgoing to a phone: period after the time, cost and daily-limit text.
    private static final String OUT_PHONE =
            "ULB7N5PUM7 Confirmed. Ksh40.00 sent to Anne Andy 0748000222 on 11/12/26 at 9:05 PM. "
                    + "New M-PESA balance is Ksh433.52. Transaction cost, Ksh0.00.  "
                    + "Amount you can transact within the day is 499,325.00. "
                    + "See all your balances now https://saf.cx/iqIzU";

    // Outgoing to an account: lowercase "confirmed", 12-digit account.
    private static final String OUT_ACCOUNT =
            "ULC7N5QGEM confirmed. Ksh50.00 sent to AIRTEL MONEY  for account 254788000111 "
                    + "on 12/12/26 at 3:25 AM New M-PESA balance is Ksh383.52. "
                    + "Transaction cost, Ksh0.00.";

    private static long eat(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Africa/Nairobi"))
                .toInstant().toEpochMilli();
    }

    // ---- incoming

    @Test
    public void parsesMaskedIncomingFirstSample() {
        Payment payment = PaymentParser.parse(SENDER, IN_MASKED_1);
        assertNotNull(payment);
        assertEquals("UKL8F4ML9O", payment.transactionId);
        assertEquals(new BigDecimal("1500.00"), payment.amount);
        assertEquals("JANE IRUNGU", payment.payerName);
        assertEquals("0799***215", payment.payerPhoneMasked);
        assertEquals(new BigDecimal("1528.52"), payment.balance);
        assertEquals(eat(2026, 11, 21, 17, 39), payment.transactionTimeMillis);
        assertEquals("MPESA", payment.smsSender);
    }

    @Test
    public void parsesMaskedIncomingSecondSample() {
        Payment payment = PaymentParser.parse(SENDER, IN_MASKED_2);
        assertNotNull(payment);
        assertEquals("UKMAY2UXRM", payment.transactionId);
        assertEquals(new BigDecimal("60.00"), payment.amount);
        assertEquals("JEFFERSON ISHERIA", payment.payerName);
        assertEquals("0707***111", payment.payerPhoneMasked);
        assertEquals(new BigDecimal("301.52"), payment.balance);
    }

    @Test
    public void incomingAirtelPhoneIsConvertedToCanonicalMask() {
        Payment payment = PaymentParser.parse(SENDER, IN_AIRTEL);
        assertNotNull(payment);
        assertEquals("ULC7N5QEWX", payment.transactionId);
        assertEquals(new BigDecimal("10.00"), payment.amount);
        assertEquals("AIRTEL MONEY - JOHN DOE", payment.payerName);
        assertEquals("0788***111", payment.payerPhoneMasked);
        assertEquals(new BigDecimal("433.52"), payment.balance);
        assertEquals(eat(2026, 12, 12, 2, 34), payment.transactionTimeMillis);
    }

    // ---- outgoing

    @Test
    public void parsesOutgoingToPhone() {
        SentPayment sent = PaymentParser.parseSent(SENDER, OUT_PHONE);
        assertNotNull(sent);
        assertEquals("ULB7N5PUM7", sent.transactionId());
        assertEquals(new BigDecimal("40.00"), sent.amount());
        assertEquals("Anne Andy", sent.recipientName());
        assertEquals("0748***222", sent.recipientPhone());
        assertNull(sent.account());
        assertEquals(new BigDecimal("433.52"), sent.balance());
        assertEquals(new BigDecimal("0.00"), sent.transactionCost());
        assertEquals(eat(2026, 12, 11, 21, 5), sent.transactionTimeMillis());
    }

    @Test
    public void parsesOutgoingToAccountWithLowercaseConfirmed() {
        SentPayment sent = PaymentParser.parseSent(SENDER, OUT_ACCOUNT);
        assertNotNull(sent);
        assertEquals("ULC7N5QGEM", sent.transactionId());
        assertEquals(new BigDecimal("50.00"), sent.amount());
        assertEquals("AIRTEL MONEY", sent.recipientName());
        assertNull(sent.recipientPhone());
        // A phone-shaped account is masked before storage.
        assertEquals("0788***111", sent.account());
        assertEquals(new BigDecimal("383.52"), sent.balance());
        assertEquals(new BigDecimal("0.00"), sent.transactionCost());
        assertEquals(eat(2026, 12, 12, 3, 25), sent.transactionTimeMillis());
    }

    @Test
    public void accountMessageIsNeverMistakenForPhoneTransfer() {
        // Regression: with a capital C the lazy name group could swallow
        // "AIRTEL MONEY for account" and read the 12-digit account as a phone.
        String capital = OUT_ACCOUNT.replace("confirmed.", "Confirmed.");
        SentPayment sent = PaymentParser.parseSent(SENDER, capital);
        assertNotNull(sent);
        assertEquals("AIRTEL MONEY", sent.recipientName());
        assertNull(sent.recipientPhone());
        assertEquals("0788***111", sent.account());
    }

    @Test
    public void nonPhoneAccountIsKeptAsGiven() {
        String payBill = "ULC7N5QGEM Confirmed. Ksh100.00 sent to KPLC PREPAID for account "
                + "ACC 12345 on 12/12/26 at 3:25 AM New M-PESA balance is Ksh283.52. "
                + "Transaction cost, Ksh5.00.";
        SentPayment sent = PaymentParser.parseSent(SENDER, payBill);
        assertNotNull(sent);
        assertEquals("KPLC PREPAID", sent.recipientName());
        assertEquals("ACC 12345", sent.account());
        assertEquals(new BigDecimal("5.00"), sent.transactionCost());
    }

    @Test
    public void outgoingMessageWithoutTransactionCostParses() {
        String noCost = OUT_PHONE.replace(" Transaction cost, Ksh0.00.", "");
        SentPayment sent = PaymentParser.parseSent(SENDER, noCost);
        assertNotNull(sent);
        assertNull(sent.transactionCost());
    }

    // ---- classification

    @Test
    public void classifiesEachDirection() {
        assertEquals(ParsedSms.Kind.INCOMING, PaymentParser.parseMessage(SENDER, IN_AIRTEL).kind);
        assertEquals(ParsedSms.Kind.OUTGOING, PaymentParser.parseMessage(SENDER, OUT_PHONE).kind);
        assertEquals(ParsedSms.Kind.OUTGOING, PaymentParser.parseMessage(SENDER, OUT_ACCOUNT).kind);
    }

    @Test
    public void convenienceMethodsDoNotCrossMatch() {
        assertNull(PaymentParser.parse(SENDER, OUT_PHONE));
        assertNull(PaymentParser.parse(SENDER, OUT_ACCOUNT));
        assertNull(PaymentParser.parseSent(SENDER, IN_AIRTEL));
        assertNull(PaymentParser.parseSent(SENDER, IN_MASKED_1));
    }

    @Test
    public void unknownTransactionFormatIsTaggedUnrecognised() {
        String reversal = "UKL8F4ML9O Confirmed. Reversal of transaction QWE123RTY4 has been "
                + "completed. Ksh250.00 returned. New M-PESA balance is Ksh900.00.";
        ParsedSms parsed = PaymentParser.parseMessage(SENDER, reversal);
        assertNotNull(parsed);
        assertEquals(ParsedSms.Kind.UNRECOGNISED, parsed.kind);
        assertEquals("UKL8F4ML9O", parsed.transactionId);
        assertEquals(new BigDecimal("250.00"), parsed.amount);
        assertNull(parsed.incoming);
        assertNull(parsed.outgoing);
    }

    @Test
    public void paidToTillIsUnrecognisedUntilSupported() {
        String till = "ULC7N5QGEM Confirmed. Ksh70.00 paid to SOME SHOP. on 12/12/26 at 3:25 AM."
                + " New M-PESA balance is Ksh313.52. Transaction cost, Ksh0.00.";
        ParsedSms parsed = PaymentParser.parseMessage(SENDER, till);
        assertNotNull(parsed);
        assertEquals(ParsedSms.Kind.UNRECOGNISED, parsed.kind);
        assertEquals(new BigDecimal("70.00"), parsed.amount);
    }

    @Test
    public void impossibleDateIsUnrecognisedNotSilentlyCorrected() {
        ParsedSms parsed = PaymentParser.parseMessage(
                SENDER, IN_MASKED_1.replace("21/11/26", "31/02/26"));
        assertNotNull(parsed);
        assertEquals(ParsedSms.Kind.UNRECOGNISED, parsed.kind);
    }

    @Test
    public void zeroAmountIsUnrecognised() {
        ParsedSms parsed = PaymentParser.parseMessage(
                SENDER, IN_MASKED_1.replace("Ksh1,500.00", "Ksh0.00"));
        assertNotNull(parsed);
        assertEquals(ParsedSms.Kind.UNRECOGNISED, parsed.kind);
    }

    // ---- ignored input

    @Test
    public void ignoresUnrelatedSms() {
        assertNull(PaymentParser.parseMessage("SAFARICOM", "Your data bundle has been activated."));
        assertNull(PaymentParser.parseMessage(SENDER, "Your M-PESA balance is Ksh100.00."));
    }

    @Test
    public void ignoresBodyWithoutTransactionId() {
        assertNull(PaymentParser.parse(SENDER, "Confirmed. You have received some money."));
    }

    @Test
    public void ignoresUntrustedSenderEvenWithValidBody() {
        assertNull(PaymentParser.parseMessage("+254700000000", IN_MASKED_1));
        assertNull(PaymentParser.parseMessage(null, IN_MASKED_1));
    }

    @Test
    public void ignoresNullBlankAndOversizedBodies() {
        assertNull(PaymentParser.parseMessage(SENDER, null));
        assertNull(PaymentParser.parseMessage(SENDER, "   "));
        assertNull(PaymentParser.parseMessage(SENDER, IN_MASKED_1 + "x".repeat(1000)));
    }

    @Test
    public void timestampDoesNotDependOnJvmDefaultZone() {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            Payment payment = PaymentParser.parse(SENDER, IN_MASKED_1);
            assertNotNull(payment);
            assertEquals(eat(2026, 11, 21, 17, 39), payment.transactionTimeMillis);
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void incomingResultExposesSamePaymentInstance() {
        ParsedSms parsed = PaymentParser.parseMessage(SENDER, IN_AIRTEL);
        assertNotNull(parsed);
        assertSame(parsed.incoming, parsed.incoming);
        assertEquals(parsed.transactionId, parsed.incoming.transactionId);
    }
}
