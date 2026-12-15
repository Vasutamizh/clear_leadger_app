package com.clearledger.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.clearledger.app.BuildConfig;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.clearledger.app.R;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import com.clearledger.app.databinding.ActivityMainBinding;
import com.clearledger.app.databinding.DialogAddAccountBinding;
import com.clearledger.app.databinding.DialogAddLoanBinding;
import com.clearledger.app.databinding.DialogAddTransactionBinding;
import com.clearledger.app.model.AccountType;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.DebtStatus;
import com.clearledger.app.model.TransactionType;
import com.clearledger.app.util.CurrencyFormatter;
import com.clearledger.app.util.LocaleHelper;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private MainViewModel viewModel;
    private List<AccountEntity> cachedAccounts = List.of();
    private int currentNavId = R.id.nav_overview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        viewModel.getAccounts().observe(this, accounts -> {
            cachedAccounts = accounts != null ? accounts : List.of();
        });

        binding.bottomNav.setOnItemSelectedListener(item -> {
            currentNavId = item.getItemId();
            Fragment fragment = switch (currentNavId) {
                case R.id.nav_ledger -> new LedgerFragment();
                case R.id.nav_accounts -> new AccountsFragment();
                case R.id.nav_loans -> new LoansFragment();
                case R.id.nav_exchange -> new SettingsExchangeFragment();
                default -> new OverviewFragment();
            };
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, fragment)
                    .commit();
            binding.fabAdd.setVisibility(currentNavId == R.id.nav_exchange ? View.GONE : View.VISIBLE);
            return true;
        });

        if (savedInstanceState == null) {
            binding.bottomNav.setSelectedItemId(R.id.nav_overview);
        }

        binding.fabAdd.setOnClickListener(v -> {
            if (currentNavId == R.id.nav_accounts) {
                openAddAccountDialog();
            } else if (currentNavId == R.id.nav_loans) {
                openAddLoanDialog();
            } else {
                openAddTransactionDialog();
            }
        });
    }

    private void openAddTransactionDialog() {
        if (cachedAccounts.isEmpty()) return;
        DialogAddTransactionBinding dBinding = DialogAddTransactionBinding.inflate(getLayoutInflater());
        String currency = LocaleHelper.getPreferredCurrency(this);

        var types = List.of(
                getString(R.string.tx_type_expense),
                getString(R.string.tx_type_income),
                getString(R.string.tx_type_transfer)
        );
        dBinding.spinnerTxType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, types));

        List<String> accountNames = cachedAccounts.stream().map(a -> a.name).toList();
        var accAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, accountNames);
        dBinding.spinnerFromAccount.setAdapter(accAdapter);
        dBinding.spinnerToAccount.setAdapter(accAdapter);
        if (cachedAccounts.size() > 1) {
            dBinding.spinnerToAccount.setSelection(1);
        }

        dBinding.spinnerTxType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                dBinding.spinnerToAccount.setVisibility(pos == 2 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_add_entry)
                .setView(dBinding.getRoot())
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    String rawAmt = dBinding.etAmount.getText().toString();
                    if (rawAmt.isBlank()) return;
                    long minor = CurrencyFormatter.parseMajorToMinorUnits(rawAmt, currency);
                    TransactionType type = switch (dBinding.spinnerTxType.getSelectedItemPosition()) {
                        case 1 -> TransactionType.INCOME;
                        case 2 -> TransactionType.TRANSFER;
                        default -> TransactionType.EXPENSE;
                    };
                    AccountEntity fromAcc = cachedAccounts.get(dBinding.spinnerFromAccount.getSelectedItemPosition());
                    Long toAccId = type == TransactionType.TRANSFER
                            ? cachedAccounts.get(dBinding.spinnerToAccount.getSelectedItemPosition()).id
                            : null;
                    viewModel.recordTransaction(
                            type,
                            minor,
                            fromAcc.id,
                            toAccId,
                            dBinding.etCategory.getText().toString().trim(),
                            dBinding.etNote.getText().toString().trim()
                    );
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void openAddAccountDialog() {
        DialogAddAccountBinding dBinding = DialogAddAccountBinding.inflate(getLayoutInflater());
        String currency = LocaleHelper.getPreferredCurrency(this);
        AccountType[] types = AccountType.values();
        List<String> labels = java.util.Arrays.stream(types).map(t -> t.name().replace('_', ' ')).toList();
        dBinding.spinnerAccountType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_add_account)
                .setView(dBinding.getRoot())
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String name = dBinding.etAccountName.getText().toString().trim();
                    if (name.isBlank()) return;
                    String rawBal = dBinding.etOpeningBalance.getText().toString();
                    long minor = rawBal.isBlank() ? 0L : CurrencyFormatter.parseMajorToMinorUnits(rawBal, currency);
                    AccountType type = types[dBinding.spinnerAccountType.getSelectedItemPosition()];
                    viewModel.addAccount(new AccountEntity(
                            name,
                            type,
                            currency,
                            minor,
                            dBinding.etInstitution.getText().toString().trim(),
                            System.currentTimeMillis()
                    ));
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void openAddLoanDialog() {
        DialogAddLoanBinding dBinding = DialogAddLoanBinding.inflate(getLayoutInflater());
        String currency = LocaleHelper.getPreferredCurrency(this);
        var dirs = List.of(getString(R.string.debt_receivable), getString(R.string.debt_payable));
        dBinding.spinnerDebtDirection.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, dirs));

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_add_loan)
                .setView(dBinding.getRoot())
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String name = dBinding.etCounterparty.getText().toString().trim();
                    String rawPrincipal = dBinding.etPrincipal.getText().toString();
                    if (name.isBlank() || rawPrincipal.isBlank()) return;
                    long minor = CurrencyFormatter.parseMajorToMinorUnits(rawPrincipal, currency);
                    int aprBps = dBinding.etApr.getText().toString().isBlank()
                            ? 0
                            : (int) Math.round(Double.parseDouble(dBinding.etApr.getText().toString()) * 100);
                    DebtDirection dir = dBinding.spinnerDebtDirection.getSelectedItemPosition() == 0
                            ? DebtDirection.RECEIVABLE
                            : DebtDirection.LOAN_PAYABLE;
                    long linkedId = cachedAccounts.isEmpty() ? 0L : cachedAccounts.get(0).id;
                    long now = System.currentTimeMillis();
                    viewModel.addLoanOrReceivable(new LoanReceivableEntity(
                            dir, name, minor, minor, aprBps,
                            now + (long) BuildConfig.DEFAULT_LOAN_DUE_DAYS * 86_400_000L,
                            linkedId, DebtStatus.OPEN, dBinding.etDebtNote.getText().toString().trim(), now
                    ));
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }
}
