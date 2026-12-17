package com.clearledger.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.R;
import com.clearledger.app.data.AppDatabase;
import com.clearledger.app.databinding.FragmentSettingsExchangeBinding;
import com.clearledger.app.util.DataExchangeService;
import com.clearledger.app.util.LocaleHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class SettingsExchangeFragment extends Fragment {

    private FragmentSettingsExchangeBinding binding;
    private MainViewModel viewModel;
    private boolean suppressSpinnerEvents = true;

    private final List<String> languageTags = Arrays.asList(BuildConfig.SUPPORTED_LOCALES.split(","));
    private final List<String> languageLabels = languageTags.stream()
            .map(tag -> {
                Locale loc = Locale.forLanguageTag(tag.trim());
                return loc.getDisplayLanguage(loc) + " (" + tag.trim() + ")";
            })
            .toList();
    private final List<String> currencies = Arrays.asList(BuildConfig.SUPPORTED_CURRENCIES.split(","));

    private final ActivityResultLauncher<String> exportCsvLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), uri -> {
                if (uri == null) return;
                AppDatabase.WRITE_EXECUTOR.execute(() -> {
                    try {
                        DataExchangeService.exportTransactionsCsv(requireContext(), uri, viewModel.getRepository());
                        showToast(getString(R.string.msg_export_success));
                    } catch (Exception e) {
                        showToast(getString(R.string.msg_operation_failed, e.getMessage()));
                    }
                });
            });

    private final ActivityResultLauncher<String[]> importCsvLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                AppDatabase.WRITE_EXECUTOR.execute(() -> {
                    try {
                        var res = DataExchangeService.importTransactionsCsv(requireContext(), uri, viewModel.getRepository());
                        showToast(getString(R.string.msg_import_success, res.importedTransactions()));
                    } catch (Exception e) {
                        showToast(getString(R.string.msg_operation_failed, e.getMessage()));
                    }
                });
            });

    private final ActivityResultLauncher<String> exportJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri == null) return;
                AppDatabase.WRITE_EXECUTOR.execute(() -> {
                    try {
                        DataExchangeService.exportJsonBackup(requireContext(), uri, viewModel.getRepository());
                        showToast(getString(R.string.msg_export_success));
                    } catch (Exception e) {
                        showToast(getString(R.string.msg_operation_failed, e.getMessage()));
                    }
                });
            });

    private final ActivityResultLauncher<String[]> importJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                AppDatabase.WRITE_EXECUTOR.execute(() -> {
                    try {
                        var res = DataExchangeService.importJsonBackup(requireContext(), uri, viewModel.getRepository());
                        showToast(getString(R.string.msg_backup_restored, res.importedAccounts(), res.importedTransactions()));
                    } catch (Exception e) {
                        showToast(getString(R.string.msg_operation_failed, e.getMessage()));
                    }
                });
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsExchangeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);

        var langAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, languageLabels);
        binding.spinnerLanguage.setAdapter(langAdapter);
        String currentTag = LocaleHelper.getCurrentLanguageTag();
        int langIdx = Math.max(0, languageTags.indexOf(currentTag.split("-")[0]));
        binding.spinnerLanguage.setSelection(langIdx);

        var currAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, currencies);
        binding.spinnerCurrency.setAdapter(currAdapter);
        int currIdx = Math.max(0, currencies.indexOf(LocaleHelper.getPreferredCurrency(requireContext())));
        binding.spinnerCurrency.setSelection(currIdx);

        binding.spinnerLanguage.post(() -> suppressSpinnerEvents = false);

        binding.spinnerLanguage.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                if (!suppressSpinnerEvents) {
                    LocaleHelper.setAppLanguage(languageTags.get(position));
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        binding.spinnerCurrency.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                if (!suppressSpinnerEvents) {
                    LocaleHelper.setPreferredCurrency(requireContext(), currencies.get(position));
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        binding.btnExportCsv.setOnClickListener(v -> exportCsvLauncher.launch(BuildConfig.EXPORT_CSV_FILENAME));
        binding.btnImportCsv.setOnClickListener(v -> importCsvLauncher.launch(new String[]{"text/csv", "text/comma-separated-values", "*/*"}));
        binding.btnExportJson.setOnClickListener(v -> exportJsonLauncher.launch(BuildConfig.EXPORT_JSON_FILENAME));
        binding.btnImportJson.setOnClickListener(v -> importJsonLauncher.launch(new String[]{"application/json", "*/*"}));

        binding.btnInfoSms.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.section_bank_sms)
                .setMessage(R.string.info_bank_sms)
                .setPositiveButton(android.R.string.ok, null)
                .show());

        binding.btnOpenBankSms.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity act) {
                act.openBankSmsDialog();
            }
        });

        binding.btnGrantSmsPerm.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity act) {
                act.requestBankSmsAndNotificationPermissions();
            }
        });

        binding.btnInfoTrash.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.action_trash)
                .setMessage(getString(R.string.info_trash, BuildConfig.TRASH_RETENTION_DAYS))
                .setPositiveButton(android.R.string.ok, null)
                .show());

        binding.btnOpenTrash.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity act) {
                act.openTrashDialog();
            }
        });

        binding.btnResetDemoData.setOnClickListener(v -> {
            viewModel.resetDemoData();
            showToast(getString(R.string.msg_demo_restored));
        });

        binding.btnClearAllData.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.action_clear_data)
                .setMessage(R.string.confirm_clear_data)
                .setPositiveButton(R.string.action_delete, (d, w) -> {
                    viewModel.clearAllData();
                    showToast(getString(R.string.msg_data_cleared));
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show());
    }

    private void showToast(String message) {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() ->
                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
        );
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
