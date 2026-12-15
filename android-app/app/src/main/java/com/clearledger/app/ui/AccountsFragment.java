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
import com.clearledger.app.databinding.FragmentListFilterBinding;
import com.clearledger.app.ui.adapter.AccountAdapter;
import com.clearledger.app.util.LocaleHelper;
import com.google.android.material.chip.Chip;
import java.util.List;

public class AccountsFragment extends Fragment {

    private FragmentListFilterBinding binding;
    private MainViewModel viewModel;
    private AccountAdapter adapter;
    private Boolean filterLiability = null;
    private List<AccountEntity> cached = List.of();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentListFilterBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        adapter = new AccountAdapter(account -> {
            if (getActivity() instanceof MainActivity act) {
                act.openAccountDialog(account);
            }
        });
        binding.rvItems.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvItems.setAdapter(adapter);

        addChip(getString(R.string.filter_all), null, true);
        addChip(getString(R.string.label_total_assets), Boolean.FALSE, false);
        addChip(getString(R.string.label_total_liabilities), Boolean.TRUE, false);

        viewModel.getAccounts().observe(getViewLifecycleOwner(), list -> {
            cached = list != null ? list : List.of();
            render();
        });
    }

    private void addChip(String label, @Nullable Boolean liabilityOnly, boolean checked) {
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
            filterLiability = liabilityOnly;
            render();
        });
        binding.chipGroupFilter.addView(chip);
    }

    private void render() {
        String currency = LocaleHelper.getPreferredCurrency(requireContext());
        List<AccountEntity> filtered = filterLiability == null
                ? cached
                : cached.stream().filter(a -> a.isLiability() == filterLiability).toList();
        adapter.submitData(filtered, currency);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
