package com.clearledger.app.ui;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import com.clearledger.app.data.LedgerRepository;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.data.entity.TrashEntryEntity;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.TransactionType;
import java.util.List;

public class MainViewModel extends AndroidViewModel {

    public record BalanceSummary(
            long totalAssetsMinor,
            long totalLiabilitiesMinor,
            long netWorthMinor,
            long totalReceivablesMinor,
            long totalLoansPayableMinor
    ) {}

    private final LedgerRepository repository;
    private final LiveData<List<AccountEntity>> accounts;
    private final LiveData<List<TransactionEntity>> transactions;
    private final LiveData<List<LoanReceivableEntity>> loansAndReceivables;
    private final LiveData<List<TrashEntryEntity>> trashEntries;
    private final MediatorLiveData<BalanceSummary> summary = new MediatorLiveData<>();

    public MainViewModel(@NonNull Application application) {
        super(application);
        this.repository = new LedgerRepository(application);
        this.accounts = repository.observeAccounts();
        this.transactions = repository.observeTransactions();
        this.loansAndReceivables = repository.observeLoansAndReceivables();
        this.trashEntries = repository.observeTrash();

        summary.addSource(accounts, a -> recomputeSummary());
        summary.addSource(loansAndReceivables, l -> recomputeSummary());
    }

    private void recomputeSummary() {
        List<AccountEntity> accList = accounts.getValue();
        List<LoanReceivableEntity> debtList = loansAndReceivables.getValue();

        long assets = 0L;
        long liabilities = 0L;
        if (accList != null) {
            for (AccountEntity acc : accList) {
                if (acc.isLiability()) {
                    liabilities += acc.balanceMinorUnits;
                } else {
                    assets += acc.balanceMinorUnits;
                }
            }
        }

        long receivables = 0L;
        long payables = 0L;
        if (debtList != null) {
            for (LoanReceivableEntity debt : debtList) {
                if (debt.direction == DebtDirection.RECEIVABLE) {
                    receivables += debt.remainingMinorUnits;
                } else {
                    payables += debt.remainingMinorUnits;
                }
            }
        }

        summary.setValue(new BalanceSummary(
                assets,
                liabilities,
                assets - liabilities,
                receivables,
                payables
        ));
    }

    public LedgerRepository getRepository() {
        return repository;
    }

    public LiveData<List<AccountEntity>> getAccounts() {
        return accounts;
    }

    public LiveData<List<TransactionEntity>> getTransactions() {
        return transactions;
    }

    public LiveData<List<LoanReceivableEntity>> getLoansAndReceivables() {
        return loansAndReceivables;
    }

    public LiveData<List<TrashEntryEntity>> getTrashEntries() {
        return trashEntries;
    }

    public LiveData<BalanceSummary> getSummary() {
        return summary;
    }

    public void addAccount(@NonNull AccountEntity account) {
        repository.addAccount(account);
    }

    public void updateAccount(@NonNull AccountEntity account) {
        repository.updateAccount(account);
    }

    public void deleteAccount(@NonNull AccountEntity account) {
        repository.deleteAccount(account);
    }

    public void deleteAccount(
            @NonNull AccountEntity account,
            @Nullable LedgerRepository.TrashCallback callback
    ) {
        repository.deleteAccountWithTrash(account, callback);
    }

    public void recordTransaction(
            @NonNull TransactionType type,
            long amountMinorUnits,
            long accountId,
            @Nullable Long toAccountId,
            @NonNull String category,
            @NonNull String note
    ) {
        recordTransaction(
                type, amountMinorUnits, accountId, toAccountId, category, note, System.currentTimeMillis()
        );
    }

    public void recordTransaction(
            @NonNull TransactionType type,
            long amountMinorUnits,
            long accountId,
            @Nullable Long toAccountId,
            @NonNull String category,
            @NonNull String note,
            long occurredAtEpochMs
    ) {
        repository.recordTransaction(
                type, amountMinorUnits, accountId, toAccountId, category, note, occurredAtEpochMs
        );
    }

    public void updateTransaction(@NonNull TransactionEntity oldTx, @NonNull TransactionEntity newTx) {
        repository.updateTransaction(oldTx, newTx);
    }

    public void deleteTransaction(@NonNull TransactionEntity tx) {
        repository.deleteTransaction(tx);
    }

    public void deleteTransaction(
            @NonNull TransactionEntity tx,
            @Nullable LedgerRepository.TrashCallback callback
    ) {
        repository.deleteTransactionWithTrash(tx, callback);
    }

    public void addLoanOrReceivable(@NonNull LoanReceivableEntity entity) {
        repository.addLoanOrReceivable(entity);
    }

    public void updateLoanOrReceivable(@NonNull LoanReceivableEntity entity) {
        repository.updateLoanOrReceivable(entity);
    }

    public void deleteLoanOrReceivable(@NonNull LoanReceivableEntity entity) {
        repository.deleteLoanOrReceivable(entity);
    }

    public void deleteLoanOrReceivable(
            @NonNull LoanReceivableEntity entity,
            @Nullable LedgerRepository.TrashCallback callback
    ) {
        repository.deleteLoanWithTrash(entity, callback);
    }

    public void restoreFromTrash(
            @NonNull TrashEntryEntity entry,
            @Nullable LedgerRepository.RestoreCallback callback
    ) {
        repository.restoreFromTrash(entry, callback);
    }

    public void permanentlyDeleteTrash(@NonNull TrashEntryEntity entry) {
        repository.permanentlyDeleteTrash(entry);
    }

    public void emptyTrash() {
        repository.emptyTrash();
    }

    public void purgeExpiredTrash() {
        repository.purgeExpiredTrash();
    }

    public void recordDebtRepayment(long loanId, long paymentMinorUnits, long accountId, @NonNull String note) {
        repository.recordDebtRepayment(loanId, paymentMinorUnits, accountId, note);
    }

    public void clearAllData() {
        repository.clearAllData();
    }

    public void resetDemoData() {
        repository.resetDemoData();
    }
}
