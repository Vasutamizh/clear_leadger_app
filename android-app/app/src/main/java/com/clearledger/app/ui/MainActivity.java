package com.clearledger.app.ui;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.R;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.data.entity.TrashEntryEntity;
import com.clearledger.app.databinding.ActivityMainBinding;
import com.clearledger.app.databinding.DialogAddAccountBinding;
import com.clearledger.app.databinding.DialogAddLoanBinding;
import com.clearledger.app.databinding.DialogAddTransactionBinding;
import com.clearledger.app.databinding.DialogBankSmsBinding;
import com.clearledger.app.databinding.DialogTrashBinding;
import com.clearledger.app.model.AccountType;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.DebtStatus;
import com.clearledger.app.model.TransactionType;
import com.clearledger.app.ui.adapter.TrashAdapter;
import com.clearledger.app.util.BankNotificationHelper;
import com.clearledger.app.util.BankSmsParser;
import com.clearledger.app.util.CurrencyFormatter;
import com.clearledger.app.util.LocaleHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private MainViewModel viewModel;
    private List<AccountEntity> cachedAccounts = List.of();
    private int currentNavId = R.id.nav_overview;
    @Nullable
    private BankSmsParser.ParsedBankAlert pendingBankAlert = null;

    private final ActivityResultLauncher<String[]> smsPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean allGranted = !result.isEmpty();
                for (Boolean granted : result.values()) {
                    if (granted == null || !granted) {
                        allGranted = false;
                        break;
                    }
                }
                Toast.makeText(
                        this,
                        allGranted ? R.string.msg_sms_permissions_granted : R.string.msg_sms_permission_needed,
                        Toast.LENGTH_LONG
                ).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        BankNotificationHelper.ensureChannel(this);

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        viewModel.purgeExpiredTrash();
        viewModel.getAccounts().observe(this, accounts -> {
            cachedAccounts = accounts != null ? accounts : List.of();
            if (pendingBankAlert != null && !cachedAccounts.isEmpty()) {
                BankSmsParser.ParsedBankAlert alert = pendingBankAlert;
                pendingBankAlert = null;
                openTransactionDialog(null, alert);
            }
        });

        binding.topAppBar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_bank_sms) {
                openBankSmsDialog();
                return true;
            } else if (id == R.id.action_trash) {
                openTrashDialog();
                return true;
            }
            return false;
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
                openAccountDialog(null);
            } else if (currentNavId == R.id.nav_loans) {
                openLoanDialog(null);
            } else {
                openTransactionDialog(null);
            }
        });

        handleBankAlertIntent(getIntent());
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleBankAlertIntent(intent);
    }

    private void handleBankAlertIntent(@Nullable Intent intent) {
        if (intent == null || !intent.getBooleanExtra(BankNotificationHelper.EXTRA_FROM_BANK_SMS, false)) {
            return;
        }
        intent.removeExtra(BankNotificationHelper.EXTRA_FROM_BANK_SMS);
        String rawType = intent.getStringExtra(BankNotificationHelper.EXTRA_TX_TYPE);
        TransactionType type;
        try {
            type = rawType != null ? TransactionType.valueOf(rawType) : TransactionType.EXPENSE;
        } catch (IllegalArgumentException e) {
            type = TransactionType.EXPENSE;
        }
        long amountMinor = intent.getLongExtra(BankNotificationHelper.EXTRA_AMOUNT_MINOR, 0L);
        String currency = intent.getStringExtra(BankNotificationHelper.EXTRA_CURRENCY);
        String bankName = intent.getStringExtra(BankNotificationHelper.EXTRA_BANK_NAME);
        String accountHint = intent.getStringExtra(BankNotificationHelper.EXTRA_ACCOUNT_HINT);
        String category = intent.getStringExtra(BankNotificationHelper.EXTRA_CATEGORY);
        String note = intent.getStringExtra(BankNotificationHelper.EXTRA_NOTE);
        long occurredAt = intent.getLongExtra(BankNotificationHelper.EXTRA_OCCURRED_AT, System.currentTimeMillis());

        BankSmsParser.ParsedBankAlert alert = new BankSmsParser.ParsedBankAlert(
                type,
                amountMinor,
                currency != null ? currency : LocaleHelper.getPreferredCurrency(this),
                bankName != null ? bankName : "Bank Alert",
                accountHint != null ? accountHint : "",
                "",
                "",
                category != null ? category : "Bank Transaction",
                note != null ? note : "",
                occurredAt
        );
        if (cachedAccounts.isEmpty()) {
            pendingBankAlert = alert;
        } else {
            openTransactionDialog(null, alert);
        }
    }

    public void requestBankSmsAndNotificationPermissions() {
        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECEIVE_SMS);
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_SMS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (needed.isEmpty()) {
            Toast.makeText(this, R.string.msg_sms_permissions_granted, Toast.LENGTH_SHORT).show();
            return;
        }
        smsPermissionLauncher.launch(needed.toArray(new String[0]));
    }

    private void showUndoSnackbar(@NonNull TrashEntryEntity entry) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            Snackbar bar = Snackbar.make(
                    binding.getRoot(),
                    getString(R.string.msg_moved_to_trash, entry.title),
                    BuildConfig.UNDO_TIMEOUT_SECONDS * 1000
            );
            bar.setAnchorView(binding.bottomNav);
            bar.setAction(R.string.action_undo, v -> viewModel.restoreFromTrash(entry, success -> runOnUiThread(() -> {
                if (success) {
                    Toast.makeText(this, getString(R.string.msg_restored_from_trash, entry.title), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, R.string.msg_restore_account_first, Toast.LENGTH_LONG).show();
                }
            })));
            bar.show();
        });
    }

    public void openTransactionDialog(@Nullable TransactionEntity existing) {
        openTransactionDialog(existing, null);
    }

    public void openTransactionDialog(
            @Nullable TransactionEntity existing,
            @Nullable BankSmsParser.ParsedBankAlert prefill
    ) {
        if (cachedAccounts.isEmpty()) {
            Toast.makeText(this, R.string.msg_need_account, Toast.LENGTH_SHORT).show();
            openAccountDialog(null);
            return;
        }
        DialogAddTransactionBinding dBinding = DialogAddTransactionBinding.inflate(getLayoutInflater());
        String currency = prefill != null && !prefill.currencyCode().isBlank()
                ? prefill.currencyCode()
                : LocaleHelper.getPreferredCurrency(this);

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

        Calendar selectedCal = Calendar.getInstance();
        if (existing != null) {
            selectedCal.setTimeInMillis(existing.occurredAtEpochMs);
        } else if (prefill != null && prefill.occurredAtEpochMs() > 0) {
            selectedCal.setTimeInMillis(prefill.occurredAtEpochMs());
        }

        Runnable updateDateTimeLabels = () -> {
            Date d = selectedCal.getTime();
            dBinding.btnPickDate.setText(DateFormat.getDateInstance(DateFormat.MEDIUM).format(d));
            dBinding.btnPickTime.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(d));
        };
        updateDateTimeLabels.run();

        dBinding.btnPickDate.setOnClickListener(v -> new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    selectedCal.set(Calendar.YEAR, year);
                    selectedCal.set(Calendar.MONTH, month);
                    selectedCal.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    updateDateTimeLabels.run();
                },
                selectedCal.get(Calendar.YEAR),
                selectedCal.get(Calendar.MONTH),
                selectedCal.get(Calendar.DAY_OF_MONTH)
        ).show());

        dBinding.btnPickTime.setOnClickListener(v -> new TimePickerDialog(
                this,
                (view, hourOfDay, minute) -> {
                    selectedCal.set(Calendar.HOUR_OF_DAY, hourOfDay);
                    selectedCal.set(Calendar.MINUTE, minute);
                    selectedCal.set(Calendar.SECOND, 0);
                    updateDateTimeLabels.run();
                },
                selectedCal.get(Calendar.HOUR_OF_DAY),
                selectedCal.get(Calendar.MINUTE),
                false
        ).show());

        dBinding.btnInfoDateTime.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.label_date)
                .setMessage(R.string.info_date_time)
                .setPositiveButton(android.R.string.ok, null)
                .show());

        if (existing != null) {
            int typeIdx = switch (existing.type) {
                case INCOME -> 1;
                case TRANSFER -> 2;
                default -> 0;
            };
            dBinding.spinnerTxType.setSelection(typeIdx);
            dBinding.spinnerToAccount.setVisibility(typeIdx == 2 ? View.VISIBLE : View.GONE);
            dBinding.etAmount.setText(CurrencyFormatter.formatPlainMajorUnits(existing.amountMinorUnits, currency));
            dBinding.etCategory.setText(existing.category);
            dBinding.etNote.setText(existing.note);

            for (int i = 0; i < cachedAccounts.size(); i++) {
                if (cachedAccounts.get(i).id == existing.accountId) {
                    dBinding.spinnerFromAccount.setSelection(i);
                }
                if (existing.toAccountId != null && cachedAccounts.get(i).id == existing.toAccountId) {
                    dBinding.spinnerToAccount.setSelection(i);
                }
            }
        } else if (prefill != null) {
            int typeIdx = switch (prefill.type()) {
                case INCOME -> 1;
                case TRANSFER -> 2;
                default -> 0;
            };
            dBinding.spinnerTxType.setSelection(typeIdx);
            dBinding.spinnerToAccount.setVisibility(typeIdx == 2 ? View.VISIBLE : View.GONE);
            if (prefill.amountMinorUnits() > 0) {
                dBinding.etAmount.setText(CurrencyFormatter.formatPlainMajorUnits(prefill.amountMinorUnits(), currency));
            }
            dBinding.etCategory.setText(prefill.category());
            dBinding.etNote.setText(prefill.note());

            String bankLower = prefill.bankName().toLowerCase(Locale.ROOT);
            for (int i = 0; i < cachedAccounts.size(); i++) {
                AccountEntity acc = cachedAccounts.get(i);
                String hay = (acc.name + " " + acc.institution).toLowerCase(Locale.ROOT);
                if ((!prefill.accountHint().isBlank() && hay.contains(prefill.accountHint().toLowerCase(Locale.ROOT)))
                        || (bankLower.contains("hdfc") && hay.contains("hdfc"))
                        || (bankLower.contains("city union") && (hay.contains("city union") || hay.contains("cub")))) {
                    dBinding.spinnerFromAccount.setSelection(i);
                    break;
                }
            }
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(existing == null ? R.string.action_add_entry : R.string.action_edit_entry)
                .setView(dBinding.getRoot())
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    String rawAmt = dBinding.etAmount.getText().toString();
                    if (rawAmt.isBlank()) return;
                    long minor = CurrencyFormatter.parseMajorToMinorUnits(rawAmt, currency);
                    if (minor <= 0) return;

                    TransactionType type = switch (dBinding.spinnerTxType.getSelectedItemPosition()) {
                        case 1 -> TransactionType.INCOME;
                        case 2 -> TransactionType.TRANSFER;
                        default -> TransactionType.EXPENSE;
                    };
                    AccountEntity fromAcc = cachedAccounts.get(dBinding.spinnerFromAccount.getSelectedItemPosition());
                    Long toAccId = type == TransactionType.TRANSFER
                            ? cachedAccounts.get(dBinding.spinnerToAccount.getSelectedItemPosition()).id
                            : null;
                    if (type == TransactionType.TRANSFER && (toAccId == null || toAccId == fromAcc.id)) {
                        return;
                    }
                    String category = dBinding.etCategory.getText().toString().trim();
                    String note = dBinding.etNote.getText().toString().trim();
                    long occurredAt = selectedCal.getTimeInMillis();

                    if (existing == null) {
                        viewModel.recordTransaction(type, minor, fromAcc.id, toAccId, category, note, occurredAt);
                    } else {
                        TransactionEntity updated = new TransactionEntity(
                                type, minor, fromAcc.id, toAccId, category, note, occurredAt
                        );
                        viewModel.updateTransaction(existing, updated);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null);

        if (existing != null) {
            builder.setNeutralButton(R.string.action_delete, (d, w) ->
                    viewModel.deleteTransaction(existing, this::showUndoSnackbar));
        }

        builder.show();
    }

    public void openAccountDialog(@Nullable AccountEntity existing) {
        DialogAddAccountBinding dBinding = DialogAddAccountBinding.inflate(getLayoutInflater());
        String currency = LocaleHelper.getPreferredCurrency(this);
        AccountType[] types = AccountType.values();
        List<String> labels = java.util.Arrays.stream(types).map(t -> t.name().replace('_', ' ')).toList();
        dBinding.spinnerAccountType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));

        if (existing != null) {
            dBinding.etAccountName.setText(existing.name);
            dBinding.etInstitution.setText(existing.institution);
            dBinding.etOpeningBalance.setText(CurrencyFormatter.formatPlainMajorUnits(existing.balanceMinorUnits, currency));
            for (int i = 0; i < types.length; i++) {
                if (types[i] == existing.type) {
                    dBinding.spinnerAccountType.setSelection(i);
                    break;
                }
            }
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(existing == null ? R.string.action_add_account : R.string.action_edit_account)
                .setView(dBinding.getRoot())
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String name = dBinding.etAccountName.getText().toString().trim();
                    if (name.isBlank()) return;
                    String rawBal = dBinding.etOpeningBalance.getText().toString();
                    long minor = rawBal.isBlank() ? 0L : CurrencyFormatter.parseMajorToMinorUnits(rawBal, currency);
                    AccountType type = types[dBinding.spinnerAccountType.getSelectedItemPosition()];
                    String institution = dBinding.etInstitution.getText().toString().trim();

                    if (existing == null) {
                        viewModel.addAccount(new AccountEntity(
                                name, type, currency, minor, institution, System.currentTimeMillis()
                        ));
                    } else {
                        existing.name = name;
                        existing.type = type;
                        existing.balanceMinorUnits = minor;
                        existing.institution = institution;
                        viewModel.updateAccount(existing);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null);

        if (existing != null) {
            builder.setNeutralButton(R.string.action_delete, (d, w) ->
                    viewModel.deleteAccount(existing, this::showUndoSnackbar));
        }

        builder.show();
    }

    public void openLoanDialog(@Nullable LoanReceivableEntity existing) {
        DialogAddLoanBinding dBinding = DialogAddLoanBinding.inflate(getLayoutInflater());
        String currency = LocaleHelper.getPreferredCurrency(this);
        var dirs = List.of(getString(R.string.debt_receivable), getString(R.string.debt_payable));
        dBinding.spinnerDebtDirection.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, dirs));

        if (existing != null) {
            dBinding.spinnerDebtDirection.setSelection(existing.direction == DebtDirection.RECEIVABLE ? 0 : 1);
            dBinding.etCounterparty.setText(existing.counterpartyName);
            dBinding.etPrincipal.setText(CurrencyFormatter.formatPlainMajorUnits(existing.principalMinorUnits, currency));
            dBinding.etApr.setText(String.format(Locale.US, "%.2f", existing.interestRateBps / 100.0));
            dBinding.etDebtNote.setText(existing.note);
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(existing == null ? R.string.action_add_loan : R.string.action_edit_loan)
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
                    String note = dBinding.etDebtNote.getText().toString().trim();

                    if (existing == null) {
                        long linkedId = cachedAccounts.isEmpty() ? 0L : cachedAccounts.get(0).id;
                        long now = System.currentTimeMillis();
                        viewModel.addLoanOrReceivable(new LoanReceivableEntity(
                                dir, name, minor, minor, aprBps,
                                now + (long) BuildConfig.DEFAULT_LOAN_DUE_DAYS * 86_400_000L,
                                linkedId, DebtStatus.OPEN, note, now
                        ));
                    } else {
                        long paidSoFar = Math.max(0L, existing.principalMinorUnits - existing.remainingMinorUnits);
                        long newRemaining = Math.max(0L, minor - paidSoFar);
                        existing.direction = dir;
                        existing.counterpartyName = name;
                        existing.principalMinorUnits = minor;
                        existing.remainingMinorUnits = newRemaining;
                        existing.interestRateBps = aprBps;
                        existing.note = note;
                        existing.status = newRemaining == 0 ? DebtStatus.SETTLED
                                : (paidSoFar > 0 ? DebtStatus.PARTIAL : DebtStatus.OPEN);
                        viewModel.updateLoanOrReceivable(existing);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null);

        if (existing != null) {
            builder.setNeutralButton(R.string.action_delete, (d, w) ->
                    viewModel.deleteLoanOrReceivable(existing, this::showUndoSnackbar));
        }

        builder.show();
    }

    public void openBankSmsDialog() {
        DialogBankSmsBinding dBinding = DialogBankSmsBinding.inflate(getLayoutInflater());

        List<String> labels = List.of(
                "HDFC Bank · UPI Debit",
                "City Union Bank (CUB) · Transfer",
                "HDFC Bank · Salary Credit",
                "City Union Bank (CUB) · UPI Payment"
        );
        List<String> senders = List.of("VM-HDFCBK", "JD-CUBANK", "AX-HDFCBK", "AD-CUBSMS");
        List<String> bodies = List.of(
                "Amt Sent Rs.1,450.00 From HDFC Bank A/c *4821 To Zomato UPI on 15-05-25 19:42. Ref 513598214560.",
                "Rs.8,500.00 debited from CUB A/c XXXXXX1092 via IMPS Fund Transfer Ref 513500874211 on 14-05-25 11:15.",
                "Credit Alert! INR 65,000.00 deposited in HDFC Bank A/c XX4821 on 01-05-25 09:30 Ref NEFT9082112.",
                "Dear Customer, Ac X1092 debited with Rs.620.00 towards Swiggy UPI on 16-05-25 21:05 Ref 513611442019 - City Union Bank."
        );

        dBinding.spinnerBankSamples.setAdapter(
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels)
        );
        dBinding.spinnerBankSamples.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                dBinding.etSmsSender.setText(senders.get(position));
                dBinding.etSmsBody.setText(bodies.get(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        dBinding.btnInfoBankSms.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_bank_alerts)
                .setMessage(R.string.info_bank_sms)
                .setPositiveButton(android.R.string.ok, null)
                .show());

        dBinding.btnGrantSmsPermissions.setOnClickListener(v -> requestBankSmsAndNotificationPermissions());

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_bank_alerts)
                .setView(dBinding.getRoot())
                .setPositiveButton(R.string.action_detect_notify, (d, w) -> {
                    String sender = dBinding.etSmsSender.getText().toString();
                    String body = dBinding.etSmsBody.getText().toString();
                    BankSmsParser.ParsedBankAlert parsed = BankSmsParser.parse(
                            sender,
                            body,
                            System.currentTimeMillis(),
                            LocaleHelper.getPreferredCurrency(this)
                    );
                    if (parsed == null) {
                        Toast.makeText(this, R.string.msg_sms_parse_failed, Toast.LENGTH_LONG).show();
                        return;
                    }
                    boolean notified = BankNotificationHelper.showBankTransactionNotification(this, parsed);
                    Toast.makeText(
                            this,
                            notified ? R.string.msg_notification_sent : R.string.msg_sms_permission_needed,
                            Toast.LENGTH_LONG
                    ).show();
                    openTransactionDialog(null, parsed);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    public void openTrashDialog() {
        DialogTrashBinding dBinding = DialogTrashBinding.inflate(getLayoutInflater());
        dBinding.tvTrashInfo.setText(getString(R.string.info_trash, BuildConfig.TRASH_RETENTION_DAYS));

        TrashAdapter adapter = new TrashAdapter(new TrashAdapter.OnTrashActionListener() {
            @Override
            public void onRestore(@NonNull TrashEntryEntity entry) {
                viewModel.restoreFromTrash(entry, success -> runOnUiThread(() -> {
                    if (success) {
                        Toast.makeText(
                                MainActivity.this,
                                getString(R.string.msg_restored_from_trash, entry.title),
                                Toast.LENGTH_SHORT
                        ).show();
                    } else {
                        Toast.makeText(
                                MainActivity.this,
                                R.string.msg_restore_account_first,
                                Toast.LENGTH_LONG
                        ).show();
                    }
                }));
            }

            @Override
            public void onDeleteForever(@NonNull TrashEntryEntity entry) {
                viewModel.permanentlyDeleteTrash(entry);
            }
        });

        dBinding.rvTrashItems.setLayoutManager(new LinearLayoutManager(this));
        dBinding.rvTrashItems.setAdapter(adapter);

        Observer<List<TrashEntryEntity>> observer = list -> {
            List<TrashEntryEntity> safe = list != null ? list : List.of();
            adapter.submitData(safe);
            dBinding.tvTrashEmpty.setVisibility(safe.isEmpty() ? View.VISIBLE : View.GONE);
            dBinding.rvTrashItems.setVisibility(safe.isEmpty() ? View.GONE : View.VISIBLE);
        };
        viewModel.getTrashEntries().observeForever(observer);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_trash)
                .setView(dBinding.getRoot())
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.action_empty_trash, (d, w) -> {
                    viewModel.emptyTrash();
                    Toast.makeText(this, R.string.msg_trash_emptied, Toast.LENGTH_SHORT).show();
                })
                .create();

        dialog.setOnDismissListener(d -> viewModel.getTrashEntries().removeObserver(observer));
        dialog.show();
    }
}
