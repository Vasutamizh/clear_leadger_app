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
import com.clearledger.app.databinding.ItemAccountBinding;
import com.clearledger.app.util.CurrencyFormatter;
import java.util.ArrayList;
import java.util.List;

public class AccountAdapter extends RecyclerView.Adapter<AccountAdapter.ViewHolder> {

    public interface OnAccountClickListener {
        void onAccountClick(@NonNull AccountEntity account);
    }

    private final List<AccountEntity> items = new ArrayList<>();
    private final OnAccountClickListener clickListener;
    private String currencyCode = BuildConfig.DEFAULT_CURRENCY;

    public AccountAdapter(@NonNull OnAccountClickListener clickListener) {
        this.clickListener = clickListener;
    }

    public void submitData(@NonNull List<AccountEntity> accounts, @NonNull String currencyCode) {
        this.items.clear();
        this.items.addAll(accounts);
        this.currencyCode = currencyCode;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAccountBinding binding = ItemAccountBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AccountEntity acc = items.get(position);
        Context ctx = holder.itemView.getContext();

        String kind = acc.isLiability()
                ? ctx.getString(R.string.label_total_liabilities)
                : ctx.getString(R.string.label_total_assets);

        holder.binding.tvAccountName.setText(acc.name);
        holder.binding.tvAccountMeta.setText(kind + " · " + acc.type.name().replace('_', ' ')
                + (acc.institution.isBlank() ? "" : " · " + acc.institution));
        holder.binding.tvAccountBalance.setText(
                CurrencyFormatter.formatMinorUnits(acc.balanceMinorUnits, currencyCode)
        );
        holder.binding.tvAccountBalance.setTextColor(ContextCompat.getColor(
                ctx, acc.isLiability() ? R.color.semantic_expense : R.color.semantic_income
        ));
        holder.itemView.setOnClickListener(v -> clickListener.onAccountClick(acc));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemAccountBinding binding;

        ViewHolder(ItemAccountBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
