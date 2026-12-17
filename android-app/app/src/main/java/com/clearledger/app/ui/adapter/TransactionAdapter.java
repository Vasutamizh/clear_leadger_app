package com.clearledger.app.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.R;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.databinding.ItemTransactionBinding;
import com.clearledger.app.util.CurrencyFormatter;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TransactionAdapter extends RecyclerView.Adapter<TransactionAdapter.ViewHolder> {

    public interface OnTransactionClickListener {
        void onTransactionClick(@NonNull TransactionEntity tx);
    }

    private final List<TransactionEntity> items = new ArrayList<>();
    private final Map<Long, String> accountNames = new HashMap<>();
    private final OnTransactionClickListener clickListener;
    private String currencyCode = BuildConfig.DEFAULT_CURRENCY;

    public TransactionAdapter(@NonNull OnTransactionClickListener clickListener) {
        this.clickListener = clickListener;
    }

    public void submitData(
            @NonNull List<TransactionEntity> transactions,
            @NonNull List<AccountEntity> accounts,
            @NonNull String currencyCode
    ) {
        this.items.clear();
        this.items.addAll(transactions);
        this.accountNames.clear();
        for (AccountEntity acc : accounts) {
            this.accountNames.put(acc.id, acc.name);
        }
        this.currencyCode = currencyCode;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemTransactionBinding binding = ItemTransactionBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TransactionEntity tx = items.get(position);
        Context ctx = holder.itemView.getContext();

        String fromName = accountNames.getOrDefault(tx.accountId, "Account #" + tx.accountId);
        String subtitle;
        String sign;
        int colorRes;

        switch (tx.type) {
            case EXPENSE -> {
                sign = "-";
                colorRes = R.color.semantic_expense;
                subtitle = ctx.getString(R.string.tx_type_expense) + " · " + fromName;
            }
            case INCOME -> {
                sign = "+";
                colorRes = R.color.semantic_income;
                subtitle = ctx.getString(R.string.tx_type_income) + " · " + fromName;
            }
            case TRANSFER -> {
                sign = "";
                colorRes = R.color.semantic_transfer;
                String toName = tx.toAccountId != null
                        ? accountNames.getOrDefault(tx.toAccountId, "Account #" + tx.toAccountId)
                        : "";
                subtitle = ctx.getString(R.string.tx_type_transfer) + " · " + fromName + " → " + toName;
            }
            default -> {
                sign = "";
                colorRes = R.color.text_primary;
                subtitle = fromName;
            }
        }

        String dateStr = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(new Date(tx.occurredAtEpochMs));
        holder.binding.tvCategory.setText(tx.category.isBlank() ? subtitle : tx.category);
        holder.binding.tvSubtitle.setText(subtitle + " · " + dateStr + (tx.note.isBlank() ? "" : " · " + tx.note));
        holder.binding.tvAmount.setText(sign + CurrencyFormatter.formatMinorUnits(tx.amountMinorUnits, currencyCode));
        holder.binding.tvAmount.setTextColor(ContextCompat.getColor(ctx, colorRes));
        holder.itemView.setOnClickListener(v -> clickListener.onTransactionClick(tx));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemTransactionBinding binding;

        ViewHolder(ItemTransactionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
