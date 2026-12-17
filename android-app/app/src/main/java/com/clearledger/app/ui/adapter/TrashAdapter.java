package com.clearledger.app.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.clearledger.app.R;
import com.clearledger.app.data.entity.TrashEntryEntity;
import com.clearledger.app.databinding.ItemTrashBinding;
import com.clearledger.app.util.CurrencyFormatter;
import java.util.ArrayList;
import java.util.List;

public class TrashAdapter extends RecyclerView.Adapter<TrashAdapter.ViewHolder> {

    public interface OnTrashActionListener {
        void onRestore(@NonNull TrashEntryEntity entry);
        void onDeleteForever(@NonNull TrashEntryEntity entry);
    }

    private final List<TrashEntryEntity> items = new ArrayList<>();
    private final OnTrashActionListener listener;

    public TrashAdapter(@NonNull OnTrashActionListener listener) {
        this.listener = listener;
    }

    public void submitData(@NonNull List<TrashEntryEntity> entries) {
        this.items.clear();
        this.items.addAll(entries);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemTrashBinding binding = ItemTrashBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TrashEntryEntity entry = items.get(position);
        Context ctx = holder.itemView.getContext();
        long now = System.currentTimeMillis();
        int daysLeft = Math.max(1, (int) Math.ceil((entry.expiresAtEpochMs - now) / 86_400_000.0));

        holder.binding.tvTrashTitle.setText(entry.title);
        String meta = entry.entityType
                + (entry.subtitle.isBlank() ? "" : " · " + entry.subtitle)
                + " · " + ctx.getString(R.string.label_days_left, daysLeft);
        holder.binding.tvTrashMeta.setText(meta);
        holder.binding.tvTrashAmount.setText(
                CurrencyFormatter.formatMinorUnits(entry.amountMinorUnits, entry.currencyCode)
        );
        holder.binding.btnRestoreTrash.setOnClickListener(v -> listener.onRestore(entry));
        holder.binding.btnDeleteTrashForever.setOnClickListener(v -> listener.onDeleteForever(entry));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemTrashBinding binding;

        ViewHolder(ItemTrashBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
