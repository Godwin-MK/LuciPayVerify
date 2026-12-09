package com.lucicorp.payverify.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.telephony.SmsMessage;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.lucicorp.payverify.data.PaymentRepository;
import com.lucicorp.payverify.model.Payment;
import com.lucicorp.payverify.PaymentParser;
import com.lucicorp.payverify.sync.SyncManager;
import com.lucicorp.payverify.ui.MainActivity;

public class SmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        if (!"android.provider.Telephony.SMS_RECEIVED".equals(intent.getAction())) {
            return;
        }

        Bundle extras = intent.getExtras();
        if (extras == null) {
            return;
        }

        Object[] pdus = (Object[]) extras.get("pdus");
        if (pdus == null || pdus.length == 0) {
            return;
        }

        String format = extras.getString("format");
        boolean inserted = false;

        for (Object pdu : pdus) {
            SmsMessage message = SmsMessage.createFromPdu((byte[]) pdu, format);
            if (message == null) {
                continue;
            }
            Payment payment = PaymentParser.parse(message.getOriginatingAddress(),
                    message.getMessageBody());
            if (payment != null) {
                PaymentRepository.get(context).insert(payment);
                inserted = true;
            }
        }

        if (inserted) {
            LocalBroadcastManager.getInstance(context)
                    .sendBroadcast(new Intent(MainActivity.ACTION_PAYMENT_RECEIVED));
            SyncManager.get(context).triggerAfterDelay(1500L);
        }
    }
}
