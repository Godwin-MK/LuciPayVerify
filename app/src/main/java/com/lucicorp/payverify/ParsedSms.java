package com.lucicorp.payverify;

import com.lucicorp.payverify.model.Payment;
import com.lucicorp.payverify.model.SentPayment;

import java.math.BigDecimal;

/**
 * Result of classifying one SMS from the trusted M-Pesa sender.
 *
 * <p>{@link Kind#UNRECOGNISED} means the message is an M-Pesa transaction
 * confirmation (transaction ID followed by "Confirmed") that no known pattern
 * matched. Only the transaction ID and, if present, the first amount are kept.
 */
public final class ParsedSms {

    public enum Kind { INCOMING, OUTGOING, UNRECOGNISED }

    public final Kind kind;
    public final String transactionId;
    public final String smsSender;
    /** Set when {@link #kind} is INCOMING. */
    public final Payment incoming;
    /** Set when {@link #kind} is OUTGOING. */
    public final SentPayment outgoing;
    /** First amount found in an UNRECOGNISED message; may be null. */
    public final BigDecimal amount;

    private ParsedSms(Kind kind, String transactionId, String smsSender,
                      Payment incoming, SentPayment outgoing, BigDecimal amount) {
        this.kind = kind;
        this.transactionId = transactionId;
        this.smsSender = smsSender;
        this.incoming = incoming;
        this.outgoing = outgoing;
        this.amount = amount;
    }

    static ParsedSms incoming(Payment payment) {
        return new ParsedSms(Kind.INCOMING, payment.transactionId, payment.smsSender,
                payment, null, payment.amount);
    }

    static ParsedSms outgoing(SentPayment payment) {
        return new ParsedSms(Kind.OUTGOING, payment.transactionId(), payment.smsSender(),
                null, payment, payment.amount());
    }

    static ParsedSms unrecognised(String transactionId, BigDecimal amount, String smsSender) {
        return new ParsedSms(Kind.UNRECOGNISED, transactionId, smsSender, null, null, amount);
    }
}
