package com.clearledger.app.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.R;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import com.clearledger.app.databinding.ItemLoanBinding;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.DebtStatus;
import com.clearledger.app.util.CurrencyFormatter;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LoanAdapter extends RecyclerView.Adapter<LoanAdapter.ViewHolder> {

    public interface OnRecordPaymentListener {
        void onRecordPayment(@NonNull LoanReceivableEntity item);
    }

    public interface OnLoanClickListener {
        void onLoanClick(@NonNull LoanReceivableEntity item);
    }

    private final List<LoanReceivableEntity> items = new ArrayList<>();
    private final OnRecordPaymentListener listener;
    private final OnLoanClickListener clickListener;
    private String currencyCode = BuildConfig.DEFAULT_CURRENCY;

    public LoanAdapter(
            @NonNull OnRecordPaymentListener listener,
            @NonNull OnLoanClickListener clickListener
    ) {
        this.listener = listener;
        this.clickListener = clickListener;
    }

    public void submitData(@NonNull List<LoanReceivableEntity> list, @NonNull String currencyCode) {
        this.items.clear();
        this.items.addAll(list);
        this.currencyCode = currencyCode;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemLoanBinding binding = ItemLoanBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        LoanReceivableEntity item = items.get(position);
        Context ctx = holder.itemView.getContext();

        String directionLabel = item.direction == DebtDirection.RECEIVABLE
                ? ctx.getString(R.string.debt_receivable)
                : ctx.getString(R.string.debt_payable);

        String statusLabel = switch (item.status) {
            case OPEN -> ctx.getString(R.string.debt_status_open);
            case PARTIAL -> ctx.getString(R.string.debt_status_partial);
            case SETTLED -> ctx.getString(R.string.debt_status_settled);
            case OVERDUE -> ctx.getString(R.string.debt_status_overdue);
        };

        String aprStr = String.format(Locale.US, "%.2f%% APR", item.interestRateBps / 100.0);
        String dueStr = DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(item.dueAtEpochMs));

        holder.binding.tvCounterparty.setText(item.counterpartyName);
        holder.binding.tvRemaining.setText(
                CurrencyFormatter.formatMinorUnits(item.remainingMinorUnits, currencyCode)
        );
        holder.binding.tvRemaining.setTextColor(ContextCompat.getColor(
                ctx,
                item.direction == DebtDirection.RECEIVABLE ? R.color.brand_primary : R.color.semantic_warning
        ));
        holder.binding.tvDebtMeta.setText(
                directionLabel + " · " + statusLabel + " · " + aprStr + " · Due " + dueStr
        );

        boolean settled = item.status == DebtStatus.SETTLED || item.remainingMinorUnits <= 0;
        holder.binding.btnRecordPayment.setVisibility(settled ? View.GONE : View.VISIBLE);
        holder.binding.btnRecordPayment.setOnClickListener(v -> listener.onRecordPayment(item));
        holder.itemView.setOnClickListener(v -> clickListener.onLoanClick(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemLoanBinding binding;

        ViewHolder(ItemLoanBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
