package com.lucicorp.payverify;

import com.lucicorp.payverify.model.Payment;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class PaymentParserTest {

    private static final String SAMPLE_1 =
            "UKL8F4ML9O Confirmed.You have received Ksh1,500.00 from JANE  IRUNGU 0799***215 "
                    + "on 21/11/26 at 5:39 PM  New M-PESA balance is Ksh1,528.52. "
                    + "Invest & earn daily interest with ZIIDI on https://saf.cx/cF6ir";

    private static final String SAMPLE_2 =
            "UKMAY2UXRM Confirmed.You have received Ksh60.00 from JEFFERSON  ISHERIA 0707***111 "
                    + "on 22/11/26 at 2:31 PM  New M-PESA balance is Ksh301.52. "
                    + "Invest & earn daily interest with ZIIDI on https://saf.cx/cF6ir";

    @Test
    public void parsesFirstSample() {
        Payment payment = PaymentParser.parse("MPESA", SAMPLE_1);
        assertNotNull(payment);
        assertEquals("UKL8F4ML9O", payment.transactionId);
        assertEquals(new BigDecimal("1500.00"), payment.amount);
        assertEquals("JANE IRUNGU", payment.payerName);
        assertEquals("0799***215", payment.payerPhoneMasked);
        assertEquals(new BigDecimal("1528.52"), payment.balance);
        assertEquals("MPESA", payment.smsSender);
    }

    @Test
    public void parsesSecondSample() {
        Payment payment = PaymentParser.parse("MPESA", SAMPLE_2);
        assertNotNull(payment);
        assertEquals("UKMAY2UXRM", payment.transactionId);
        assertEquals(new BigDecimal("60.00"), payment.amount);
        assertEquals("JEFFERSON ISHERIA", payment.payerName);
        assertEquals("0707***111", payment.payerPhoneMasked);
        assertEquals(new BigDecimal("301.52"), payment.balance);
    }

    @Test
    public void ignoresUnrelatedSms() {
        assertNull(PaymentParser.parse("SAFARICOM", "Your data bundle has been activated."));
    }

    @Test
    public void ignoresMalformedBody() {
        assertNull(PaymentParser.parse("MPESA", "Confirmed. You have received some money."));
    }
}
