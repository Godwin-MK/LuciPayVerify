package com.lucicorp.payverify.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.telephony.SmsMessage;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.lucicorp.payverify.ParsedSms;
import com.lucicorp.payverify.PaymentParser;
import com.lucicorp.payverify.data.PaymentRepository;
import com.lucicorp.payverify.sync.SyncManager;
import com.lucicorp.payverify.ui.MainActivity;
import com.lucicorp.payverify.util.SmsParts;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
        List<String> senders = new ArrayList<>();
        List<String> bodies = new ArrayList<>();
        for (Object pdu : pdus) {
            SmsMessage message = SmsMessage.createFromPdu((byte[]) pdu, format);
            if (message == null) {
                continue;
            }
            senders.add(message.getOriginatingAddress());
            bodies.add(message.getMessageBody());
        }

        // A long SMS arrives as several PDUs; parse the reassembled body so the
        // balance clause is not cut off at a segment boundary.
        boolean inserted = false;
        boolean incomingInserted = false;
        for (Map.Entry<String, String> sms : SmsParts.groupBySender(senders, bodies).entrySet()) {
            ParsedSms parsed = PaymentParser.parseMessage(sms.getKey(), sms.getValue());
            if (parsed == null) {
                continue;
            }
            PaymentRepository.get(context).insert(parsed);
            inserted = true;
            if (parsed.kind == ParsedSms.Kind.INCOMING) {
                incomingInserted = true;
            }
        }

        if (inserted) {
            LocalBroadcastManager.getInstance(context)
                    .sendBroadcast(new Intent(MainActivity.ACTION_PAYMENT_RECEIVED));
        }
        if (incomingInserted) {
            // Only incoming payments are verified; outgoing and unrecognised rows are not.
            SyncManager.get(context).triggerAfterDelay(1500L);
        }
    }
}
