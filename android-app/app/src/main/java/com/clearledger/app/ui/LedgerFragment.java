package com.clearledger.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.clearledger.app.R;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.databinding.FragmentListFilterBinding;
import com.clearledger.app.model.TransactionType;
import com.clearledger.app.ui.adapter.TransactionAdapter;
import com.clearledger.app.util.LocaleHelper;
import com.google.android.material.chip.Chip;
import java.util.List;

public class LedgerFragment extends Fragment {

    private FragmentListFilterBinding binding;
    private MainViewModel viewModel;
    private TransactionAdapter adapter;
    private TransactionType activeFilter = null;
    private List<AccountEntity> cachedAccounts = List.of();
    private List<TransactionEntity> cachedTxs = List.of();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentListFilterBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        adapter = new TransactionAdapter(tx -> {
            if (getActivity() instanceof MainActivity act) {
                act.openTransactionDialog(tx);
            }
        });
        binding.rvItems.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvItems.setAdapter(adapter);

        setupFilterChips();

        viewModel.getAccounts().observe(getViewLifecycleOwner(), list -> {
            cachedAccounts = list != null ? list : List.of();
            render();
        });
        viewModel.getTransactions().observe(getViewLifecycleOwner(), list -> {
            cachedTxs = list != null ? list : List.of();
            render();
        });
    }

    private void setupFilterChips() {
        addChip(getString(R.string.filter_all), null, true);
        addChip(getString(R.string.tx_type_expense), TransactionType.EXPENSE, false);
        addChip(getString(R.string.tx_type_income), TransactionType.INCOME, false);
        addChip(getString(R.string.tx_type_transfer), TransactionType.TRANSFER, false);
    }

    private void addChip(String label, @Nullable TransactionType type, boolean checked) {
        Chip chip = new Chip(requireContext());
        chip.setText(label);
        chip.setCheckable(true);
        chip.setChecked(checked);
        chip.setChipBackgroundColor(ContextCompat.getColorStateList(requireContext(), R.color.chip_bg_color));
        chip.setTextColor(ContextCompat.getColorStateList(requireContext(), R.color.chip_text_color));
        chip.setChipStrokeColor(ContextCompat.getColorStateList(requireContext(), R.color.chip_stroke_color));
        chip.setChipStrokeWidth(getResources().getDisplayMetrics().density);
        chip.setCheckedIconVisible(false);
        chip.setElevation(0f);
        chip.setOnClickListener(v -> {
            activeFilter = type;
            render();
        });
        binding.chipGroupFilter.addView(chip);
    }

    private void render() {
        String currency = LocaleHelper.getPreferredCurrency(requireContext());
        List<TransactionEntity> filtered = activeFilter == null
                ? cachedTxs
                : cachedTxs.stream().filter(t -> t.type == activeFilter).toList();
        adapter.submitData(filtered, cachedAccounts, currency);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
