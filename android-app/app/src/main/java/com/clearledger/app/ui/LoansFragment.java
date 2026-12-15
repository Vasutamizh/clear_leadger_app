package com.clearledger.app.ui;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.clearledger.app.R;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import com.clearledger.app.databinding.FragmentListFilterBinding;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.ui.adapter.LoanAdapter;
import com.clearledger.app.util.CurrencyFormatter;
import com.clearledger.app.util.LocaleHelper;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;

public class LoansFragment extends Fragment {

    private FragmentListFilterBinding binding;
    private MainViewModel viewModel;
    private LoanAdapter adapter;
    private DebtDirection activeDirection = null;
    private List<LoanReceivableEntity> cachedLoans = List.of();
    private List<AccountEntity> cachedAccounts = List.of();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentListFilterBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        adapter = new LoanAdapter(this::promptRepaymentDialog, loan -> {
            if (getActivity() instanceof MainActivity act) {
                act.openLoanDialog(loan);
            }
        });
        binding.rvItems.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvItems.setAdapter(adapter);

        addChip(getString(R.string.filter_all), null, true);
        addChip(getString(R.string.debt_receivable), DebtDirection.RECEIVABLE, false);
        addChip(getString(R.string.debt_payable), DebtDirection.LOAN_PAYABLE, false);

        viewModel.getAccounts().observe(getViewLifecycleOwner(), list -> {
            cachedAccounts = list != null ? list : List.of();
        });
        viewModel.getLoansAndReceivables().observe(getViewLifecycleOwner(), list -> {
            cachedLoans = list != null ? list : List.of();
            render();
        });
    }

    private void addChip(String label, @Nullable DebtDirection direction, boolean checked) {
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
            activeDirection = direction;
            render();
        });
        binding.chipGroupFilter.addView(chip);
    }

    private void render() {
        String currency = LocaleHelper.getPreferredCurrency(requireContext());
        List<LoanReceivableEntity> filtered = activeDirection == null
                ? cachedLoans
                : cachedLoans.stream().filter(l -> l.direction == activeDirection).toList();
        adapter.submitData(filtered, currency);
    }

    private void promptRepaymentDialog(@NonNull LoanReceivableEntity item) {
        if (cachedAccounts.isEmpty()) return;
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * density);

        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint(R.string.hint_amount);
        input.setBackgroundResource(R.drawable.bg_input_box);
        input.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        input.setHintTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted));
        input.setPadding(pad, Math.round(12 * density), pad, Math.round(12 * density));

        FrameLayout wrapper = new FrameLayout(requireContext());
        wrapper.setPadding(pad, Math.round(8 * density), pad, 0);
        wrapper.addView(input);

        String currency = LocaleHelper.getPreferredCurrency(requireContext());
        long defaultAccountId = item.linkedAccountId > 0 ? item.linkedAccountId : cachedAccounts.get(0).id;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.action_record_payment) + " — " + item.counterpartyName)
                .setView(wrapper)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String raw = input.getText().toString();
                    if (!raw.isBlank()) {
                        long minor = CurrencyFormatter.parseMajorToMinorUnits(raw, currency);
                        viewModel.recordDebtRepayment(item.id, minor, defaultAccountId, "Settlement");
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
