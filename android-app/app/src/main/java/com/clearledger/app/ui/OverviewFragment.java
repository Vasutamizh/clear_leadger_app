package com.clearledger.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.R;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.databinding.FragmentOverviewBinding;
import com.clearledger.app.ui.adapter.TransactionAdapter;
import com.clearledger.app.util.CurrencyFormatter;
import com.clearledger.app.util.LocaleHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;

public class OverviewFragment extends Fragment {

    private FragmentOverviewBinding binding;
    private MainViewModel viewModel;
    private TransactionAdapter adapter;
    private List<AccountEntity> cachedAccounts = List.of();
    private List<TransactionEntity> cachedTxs = List.of();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentOverviewBinding.inflate(inflater, container, false);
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
        binding.rvRecentTransactions.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvRecentTransactions.setAdapter(adapter);

        String currency = LocaleHelper.getPreferredCurrency(requireContext());

        binding.btnInfoNetWorth.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.label_net_worth)
                .setMessage(R.string.info_net_worth)
                .setPositiveButton(android.R.string.ok, null)
                .show());

        viewModel.getSummary().observe(getViewLifecycleOwner(), summary -> {
            if (summary == null) return;
            binding.tvNetWorth.setText(CurrencyFormatter.formatMinorUnits(summary.netWorthMinor(), currency));
            binding.tvTotalAssets.setText(CurrencyFormatter.formatMinorUnits(summary.totalAssetsMinor(), currency));
            binding.tvTotalLiabilities.setText(CurrencyFormatter.formatMinorUnits(summary.totalLiabilitiesMinor(), currency));
            binding.tvReceivables.setText(CurrencyFormatter.formatMinorUnits(summary.totalReceivablesMinor(), currency));
            binding.tvLoansPayable.setText(CurrencyFormatter.formatMinorUnits(summary.totalLoansPayableMinor(), currency));
        });

        viewModel.getAccounts().observe(getViewLifecycleOwner(), accounts -> {
            cachedAccounts = accounts != null ? accounts : List.of();
            refreshRecent(currency);
        });

        viewModel.getTransactions().observe(getViewLifecycleOwner(), txs -> {
            cachedTxs = txs != null ? txs : List.of();
            refreshRecent(currency);
        });
    }

    private void refreshRecent(String currency) {
        int limit = Math.max(1, BuildConfig.RECENT_TX_LIMIT);
        List<TransactionEntity> top = cachedTxs.size() > limit ? cachedTxs.subList(0, limit) : cachedTxs;
        adapter.submitData(top, cachedAccounts, currency);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
