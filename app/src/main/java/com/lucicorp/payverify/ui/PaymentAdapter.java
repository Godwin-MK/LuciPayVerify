package com.lucicorp.payverify.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.lucicorp.payverify.R;
import com.lucicorp.payverify.data.PaymentEntity;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class PaymentAdapter extends RecyclerView.Adapter<PaymentAdapter.ViewHolder> {

    private final List<PaymentEntity> items = new ArrayList<>();

    public void submit(List<PaymentEntity> rows) {
        items.clear();
        if (rows != null) {
            items.addAll(rows);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_payment, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        PaymentEntity payment = items.get(position);
        android.content.Context context = holder.itemView.getContext();
        boolean outgoing = PaymentEntity.DIRECTION_OUT.equals(payment.direction);
        boolean unrecognised = PaymentEntity.DIRECTION_UNKNOWN.equals(payment.direction);
        holder.transactionId.setText(payment.transactionId);

        // Holders are recycled, so the amount colour is set on every bind.
        String amountText = payment.amountText == null ? "" : payment.amountText;
        if (unrecognised) {
            holder.amount.setText(amountText.isEmpty()
                    ? context.getString(R.string.amount_unknown) : amountText);
            holder.amount.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        } else if (outgoing) {
            holder.amount.setText("-" + amountText);
            holder.amount.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        } else {
            holder.amount.setText(amountText);
            holder.amount.setTextColor(ContextCompat.getColor(context, R.color.accent));
        }

        StringBuilder payer = new StringBuilder();
        if (unrecognised) {
            payer.append(context.getString(R.string.payer_unrecognised));
        } else {
            if (payment.payerName != null && !payment.payerName.isEmpty()) {
                payer.append(outgoing
                        ? context.getString(R.string.recipient_to, payment.payerName)
                        : payment.payerName);
            }
            if (payment.payerPhoneMasked != null && !payment.payerPhoneMasked.isEmpty()) {
                if (payer.length() > 0) {
                    payer.append("  ");
                }
                payer.append(payment.payerPhoneMasked);
            }
            if (outgoing && payment.account != null && !payment.account.isEmpty()) {
                if (payer.length() > 0) {
                    payer.append("  ");
                }
                payer.append(context.getString(R.string.account_label, payment.account));
            }
        }
        holder.payer.setText(payer.toString());

        holder.time.setText(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date(payment.transactionTimeMillis)));

        bindMatchStatus(holder, payment);
    }

    private void bindMatchStatus(ViewHolder holder, PaymentEntity payment) {
        int colorRes;
        String label;
        String status = payment.matchStatus;
        if (PaymentEntity.DIRECTION_OUT.equals(payment.direction)) {
            boolean hasFee = payment.transactionCostText != null
                    && !payment.transactionCostText.isEmpty();
            label = hasFee
                    ? holder.itemView.getContext().getString(
                            R.string.match_outgoing_fee, payment.transactionCostText)
                    : holder.itemView.getContext().getString(R.string.match_outgoing);
            colorRes = R.color.text_secondary;
        } else if (PaymentEntity.DIRECTION_UNKNOWN.equals(payment.direction)) {
            label = holder.itemView.getContext().getString(R.string.match_unrecognised);
            colorRes = R.color.text_secondary;
        } else if (PaymentEntity.MATCH_MATCHED.equals(status)) {
            label = holder.itemView.getContext().getString(R.string.match_matched)
                    + (payment.verificationReference == null || payment.verificationReference.isEmpty()
                    ? "" : " · " + payment.verificationReference);
            colorRes = R.color.accent;
        } else if (PaymentEntity.MATCH_MISMATCH.equals(status)) {
            label = describeMismatch(holder, payment);
            colorRes = R.color.text_secondary;
        } else if (PaymentEntity.MATCH_NO_EXPECTED.equals(status)) {
            label = holder.itemView.getContext().getString(R.string.match_no_expected);
            colorRes = R.color.text_secondary;
        } else if (PaymentEntity.MATCH_FAILED.equals(status)) {
            label = holder.itemView.getContext().getString(R.string.match_failed);
            colorRes = R.color.text_secondary;
        } else if (PaymentEntity.MATCH_UNSUPPORTED.equals(status)) {
            label = holder.itemView.getContext().getString(R.string.match_unsupported)
                    + (payment.verificationReason == null || payment.verificationReason.isEmpty()
                    ? "" : " · " + payment.verificationReason);
            colorRes = R.color.text_secondary;
        } else {
            label = holder.itemView.getContext().getString(R.string.match_not_verified);
            colorRes = R.color.text_secondary;
        }
        holder.match.setText(label);
        holder.match.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), colorRes));
    }

    private String describeMismatch(ViewHolder holder, PaymentEntity payment) {
        String reason = payment.verificationReason;
        if (reason == null || reason.isEmpty()) {
            return holder.itemView.getContext().getString(R.string.match_mismatch);
        }
        return holder.itemView.getContext().getString(R.string.match_mismatch) + " · " + reason;
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView transactionId;
        final TextView amount;
        final TextView payer;
        final TextView time;
        final TextView match;

        ViewHolder(View itemView) {
            super(itemView);
            transactionId = itemView.findViewById(R.id.txIdText);
            amount = itemView.findViewById(R.id.amountText);
            payer = itemView.findViewById(R.id.payerText);
            time = itemView.findViewById(R.id.timeText);
            match = itemView.findViewById(R.id.matchText);
        }
    }
}
