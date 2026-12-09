package com.lucicorp.payverify.data;

/** Local copy of a LuciCorp expected payment (extracted fields only). */
public final class ExpectedPaymentEntity {
    public int remoteId;
    public int saleId;
    public String saleNumber;
    public String reference;
    public long amountCents;
    public String payerPhoneMasked;
    public String method;
    public String status;
    public long syncedMillis;
}
