package com.clearledger.app.data;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.data.dao.AccountDao;
import com.clearledger.app.data.dao.LoanReceivableDao;
import com.clearledger.app.data.dao.TransactionDao;
import com.clearledger.app.data.dao.TrashDao;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.DebtRepaymentEntity;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.data.entity.TrashEntryEntity;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.DebtStatus;
import com.clearledger.app.model.TransactionType;
import com.google.gson.Gson;
import java.util.List;

public class LedgerRepository {

    public interface TrashCallback {
        void onTrashed(@NonNull TrashEntryEntity trashEntry);
    }

    public interface RestoreCallback {
        void onRestored(boolean success);
    }

    public static class AccountTrashPayload {
        public AccountEntity account;
        public List<TransactionEntity> linkedTransactions;
    }

    private static final Gson GSON = new Gson();
    private static final long DAY_MS = 86_400_000L;

    private final AppDatabase db;
    private final AccountDao accountDao;
    private final TransactionDao transactionDao;
    private final LoanReceivableDao loanDao;
    private final TrashDao trashDao;

    public LedgerRepository(@NonNull Context context) {
        this.db = AppDatabase.getInstance(context);
        this.accountDao = db.accountDao();
        this.transactionDao = db.transactionDao();
        this.loanDao = db.loanReceivableDao();
        this.trashDao = db.trashDao();
    }

    public LiveData<List<AccountEntity>> observeAccounts() {
        return accountDao.observeAll();
    }

    public LiveData<List<TransactionEntity>> observeTransactions() {
        return transactionDao.observeAll();
    }

    public LiveData<List<LoanReceivableEntity>> observeLoansAndReceivables() {
        return loanDao.observeAll();
    }

    public LiveData<List<TrashEntryEntity>> observeTrash() {
        return trashDao.observeAll();
    }

    public void addAccount(@NonNull AccountEntity account) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> accountDao.insert(account));
    }

    public void updateAccount(@NonNull AccountEntity account) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> accountDao.update(account));
    }

    public void deleteAccount(@NonNull AccountEntity account) {
        deleteAccountWithTrash(account, null);
    }

    public void deleteAccountWithTrash(@NonNull AccountEntity account, @Nullable TrashCallback callback) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> {
            final TrashEntryEntity[] created = new TrashEntryEntity[1];
            db.runInTransaction(() -> {
                long now = System.currentTimeMillis();
                long expires = now + (long) BuildConfig.TRASH_RETENTION_DAYS * DAY_MS;

                AccountTrashPayload payload = new AccountTrashPayload();
                payload.account = account;
                payload.linkedTransactions = transactionDao.getForAccountSync(account.id);

                String subtitle = account.type.name().replace('_', ' ')
                        + (account.institution.isBlank() ? "" : " · " + account.institution);
                TrashEntryEntity entry = new TrashEntryEntity(
                        "ACCOUNT",
                        account.name,
                        subtitle,
                        account.balanceMinorUnits,
                        account.currencyCode,
                        GSON.toJson(payload),
                        now,
                        expires
                );
                entry.id = trashDao.insert(entry);
                created[0] = entry;

                transactionDao.deleteByToAccountIdSync(account.id);
                accountDao.delete(account);
            });
            if (callback != null && created[0] != null) {
                callback.onTrashed(created[0]);
            }
        });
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
        if (amountMinorUnits <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        AppDatabase.WRITE_EXECUTOR.execute(() -> db.runInTransaction(() -> {
            TransactionEntity tx = new TransactionEntity(
                    type, amountMinorUnits, accountId, toAccountId, category, note, occurredAtEpochMs
            );
            applyBalanceEffectSync(tx);
            transactionDao.insert(tx);
        }));
    }

    public void updateTransaction(@NonNull TransactionEntity oldTx, @NonNull TransactionEntity newTx) {
        if (newTx.amountMinorUnits <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        AppDatabase.WRITE_EXECUTOR.execute(() -> db.runInTransaction(() -> {
            reverseBalanceEffectSync(oldTx);
            applyBalanceEffectSync(newTx);
            newTx.id = oldTx.id;
            transactionDao.update(newTx);
        }));
    }

    public void deleteTransaction(@NonNull TransactionEntity tx) {
        deleteTransactionWithTrash(tx, null);
    }

    public void deleteTransactionWithTrash(@NonNull TransactionEntity tx, @Nullable TrashCallback callback) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> {
            final TrashEntryEntity[] created = new TrashEntryEntity[1];
            db.runInTransaction(() -> {
                long now = System.currentTimeMillis();
                long expires = now + (long) BuildConfig.TRASH_RETENTION_DAYS * DAY_MS;

                AccountEntity acc = accountDao.findByIdSync(tx.accountId);
                String currency = acc != null ? acc.currencyCode : BuildConfig.DEFAULT_CURRENCY;
                String title = tx.category.isBlank() ? tx.type.name() : tx.category;
                String subtitle = tx.type.name() + (acc != null ? " · " + acc.name : "");

                TrashEntryEntity entry = new TrashEntryEntity(
                        "TRANSACTION",
                        title,
                        subtitle,
                        tx.amountMinorUnits,
                        currency,
                        GSON.toJson(tx),
                        now,
                        expires
                );
                entry.id = trashDao.insert(entry);
                created[0] = entry;

                reverseBalanceEffectSync(tx);
                transactionDao.delete(tx);
            });
            if (callback != null && created[0] != null) {
                callback.onTrashed(created[0]);
            }
        });
    }

    private void applyBalanceEffectSync(@NonNull TransactionEntity tx) {
        AccountEntity source = accountDao.findByIdSync(tx.accountId);
        if (source == null) {
            throw new IllegalStateException("Source account not found");
        }
        switch (tx.type) {
            case EXPENSE -> accountDao.adjustBalanceSync(
                    source.id, source.isLiability() ? tx.amountMinorUnits : -tx.amountMinorUnits
            );
            case INCOME -> accountDao.adjustBalanceSync(
                    source.id, source.isLiability() ? -tx.amountMinorUnits : tx.amountMinorUnits
            );
            case TRANSFER -> {
                if (tx.toAccountId == null || tx.toAccountId == tx.accountId) {
                    throw new IllegalArgumentException("Transfer requires a distinct destination account");
                }
                AccountEntity target = accountDao.findByIdSync(tx.toAccountId);
                if (target == null) {
                    throw new IllegalStateException("Destination account not found");
                }
                accountDao.adjustBalanceSync(
                        source.id, source.isLiability() ? tx.amountMinorUnits : -tx.amountMinorUnits
                );
                accountDao.adjustBalanceSync(
                        target.id, target.isLiability() ? -tx.amountMinorUnits : tx.amountMinorUnits
                );
            }
        }
    }

    private void reverseBalanceEffectSync(@NonNull TransactionEntity tx) {
        AccountEntity source = accountDao.findByIdSync(tx.accountId);
        if (source == null) {
            return;
        }
        switch (tx.type) {
            case EXPENSE -> accountDao.adjustBalanceSync(
                    source.id, source.isLiability() ? -tx.amountMinorUnits : tx.amountMinorUnits
            );
            case INCOME -> accountDao.adjustBalanceSync(
                    source.id, source.isLiability() ? tx.amountMinorUnits : -tx.amountMinorUnits
            );
            case TRANSFER -> {
                accountDao.adjustBalanceSync(
                        source.id, source.isLiability() ? -tx.amountMinorUnits : tx.amountMinorUnits
                );
                if (tx.toAccountId != null) {
                    AccountEntity target = accountDao.findByIdSync(tx.toAccountId);
                    if (target != null) {
                        accountDao.adjustBalanceSync(
                                target.id, target.isLiability() ? tx.amountMinorUnits : -tx.amountMinorUnits
                        );
                    }
                }
            }
        }
    }

    public void addLoanOrReceivable(@NonNull LoanReceivableEntity entity) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> loanDao.insert(entity));
    }

    public void updateLoanOrReceivable(@NonNull LoanReceivableEntity entity) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> loanDao.update(entity));
    }

    public void deleteLoanOrReceivable(@NonNull LoanReceivableEntity entity) {
        deleteLoanWithTrash(entity, null);
    }

    public void deleteLoanWithTrash(@NonNull LoanReceivableEntity entity, @Nullable TrashCallback callback) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> {
            final TrashEntryEntity[] created = new TrashEntryEntity[1];
            db.runInTransaction(() -> {
                long now = System.currentTimeMillis();
                long expires = now + (long) BuildConfig.TRASH_RETENTION_DAYS * DAY_MS;

                TrashEntryEntity entry = new TrashEntryEntity(
                        "LOAN",
                        entity.counterpartyName,
                        entity.direction.name(),
                        entity.remainingMinorUnits,
                        BuildConfig.DEFAULT_CURRENCY,
                        GSON.toJson(entity),
                        now,
                        expires
                );
                entry.id = trashDao.insert(entry);
                created[0] = entry;

                loanDao.delete(entity);
            });
            if (callback != null && created[0] != null) {
                callback.onTrashed(created[0]);
            }
        });
    }

    public void restoreFromTrash(@NonNull TrashEntryEntity entry, @Nullable RestoreCallback callback) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> {
            final boolean[] ok = {false};
            db.runInTransaction(() -> {
                switch (entry.entityType) {
                    case "TRANSACTION" -> {
                        TransactionEntity tx = GSON.fromJson(entry.payloadJson, TransactionEntity.class);
                        if (tx == null) return;
                        AccountEntity fromAcc = accountDao.findByIdSync(tx.accountId);
                        if (fromAcc == null) return;
                        if (tx.toAccountId != null && accountDao.findByIdSync(tx.toAccountId) == null) return;
                        applyBalanceEffectSync(tx);
                        tx.id = 0;
                        transactionDao.insert(tx);
                        trashDao.delete(entry);
                        ok[0] = true;
                    }
                    case "ACCOUNT" -> {
                        AccountTrashPayload payload = GSON.fromJson(entry.payloadJson, AccountTrashPayload.class);
                        if (payload == null || payload.account == null) return;
                        accountDao.insert(payload.account);
                        if (payload.linkedTransactions != null) {
                            for (TransactionEntity tx : payload.linkedTransactions) {
                                transactionDao.insert(tx);
                            }
                        }
                        trashDao.delete(entry);
                        ok[0] = true;
                    }
                    case "LOAN" -> {
                        LoanReceivableEntity loan = GSON.fromJson(entry.payloadJson, LoanReceivableEntity.class);
                        if (loan == null) return;
                        loan.id = 0;
                        loanDao.insert(loan);
                        trashDao.delete(entry);
                        ok[0] = true;
                    }
                }
            });
            if (callback != null) {
                callback.onRestored(ok[0]);
            }
        });
    }

    public void permanentlyDeleteTrash(@NonNull TrashEntryEntity entry) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> trashDao.delete(entry));
    }

    public void emptyTrash() {
        AppDatabase.WRITE_EXECUTOR.execute(trashDao::deleteAllSync);
    }

    public void purgeExpiredTrash() {
        AppDatabase.WRITE_EXECUTOR.execute(() -> trashDao.deleteExpiredSync(System.currentTimeMillis()));
    }

    public void clearAllData() {
        AppDatabase.WRITE_EXECUTOR.execute(() -> db.runInTransaction(() -> {
            long now = System.currentTimeMillis();
            long expires = now + (long) BuildConfig.TRASH_RETENTION_DAYS * DAY_MS;

            for (TransactionEntity tx : transactionDao.getAllSync()) {
                trashDao.insert(new TrashEntryEntity(
                        "TRANSACTION",
                        tx.category.isBlank() ? tx.type.name() : tx.category,
                        tx.type.name(),
                        tx.amountMinorUnits,
                        BuildConfig.DEFAULT_CURRENCY,
                        GSON.toJson(tx),
                        now,
                        expires
                ));
            }
            for (LoanReceivableEntity loan : loanDao.getAllSync()) {
                trashDao.insert(new TrashEntryEntity(
                        "LOAN",
                        loan.counterpartyName,
                        loan.direction.name(),
                        loan.remainingMinorUnits,
                        BuildConfig.DEFAULT_CURRENCY,
                        GSON.toJson(loan),
                        now,
                        expires
                ));
            }
            for (AccountEntity acc : accountDao.getAllSync()) {
                AccountTrashPayload payload = new AccountTrashPayload();
                payload.account = acc;
                payload.linkedTransactions = List.of();
                trashDao.insert(new TrashEntryEntity(
                        "ACCOUNT",
                        acc.name,
                        acc.type.name().replace('_', ' '),
                        acc.balanceMinorUnits,
                        acc.currencyCode,
                        GSON.toJson(payload),
                        now,
                        expires
                ));
            }

            transactionDao.deleteAllSync();
            loanDao.deleteAllSync();
            accountDao.deleteAllSync();
        }));
    }

    public void resetDemoData() {
        AppDatabase.WRITE_EXECUTOR.execute(() -> db.runInTransaction(() -> {
            transactionDao.deleteAllSync();
            loanDao.deleteAllSync();
            accountDao.deleteAllSync();
            AppDatabase.seedDemoDataSync(db);
        }));
    }

    public void recordDebtRepayment(long loanId, long paymentMinorUnits, long settlementAccountId, @NonNull String note) {
        if (paymentMinorUnits <= 0) {
            throw new IllegalArgumentException("Payment must be positive");
        }
        AppDatabase.WRITE_EXECUTOR.execute(() -> db.runInTransaction(() -> {
            LoanReceivableEntity debt = loanDao.findByIdSync(loanId);
            AccountEntity account = accountDao.findByIdSync(settlementAccountId);
            if (debt == null || account == null) {
                return;
            }
            long applied = Math.min(paymentMinorUnits, debt.remainingMinorUnits);
            debt.remainingMinorUnits -= applied;
            if (debt.remainingMinorUnits <= 0) {
                debt.remainingMinorUnits = 0;
                debt.status = DebtStatus.SETTLED;
            } else {
                debt.status = DebtStatus.PARTIAL;
            }
            loanDao.update(debt);

            long now = System.currentTimeMillis();
            loanDao.insertRepayment(new DebtRepaymentEntity(loanId, applied, settlementAccountId, now, note));

            TransactionType txType = debt.direction == DebtDirection.RECEIVABLE
                    ? TransactionType.INCOME
                    : TransactionType.EXPENSE;
            long delta = switch (txType) {
                case INCOME -> account.isLiability() ? -applied : applied;
                case EXPENSE -> account.isLiability() ? applied : -applied;
                case TRANSFER -> 0L;
            };
            accountDao.adjustBalanceSync(account.id, delta);

            String category = debt.direction == DebtDirection.RECEIVABLE
                    ? "Receivable Collection"
                    : "Loan Repayment";
            transactionDao.insert(new TransactionEntity(
                    txType, applied, settlementAccountId, null, category,
                    debt.counterpartyName + (note.isBlank() ? "" : " - " + note), now
            ));
        }));
    }

    public List<AccountEntity> getAccountsSnapshotSync() {
        return accountDao.getAllSync();
    }

    public List<TransactionEntity> getTransactionsSnapshotSync() {
        return transactionDao.getAllSync();
    }

    public List<LoanReceivableEntity> getLoansSnapshotSync() {
        return loanDao.getAllSync();
    }

    public void replaceAllFromBackupSync(
            @NonNull List<AccountEntity> accounts,
            @NonNull List<TransactionEntity> transactions,
            @NonNull List<LoanReceivableEntity> loans
    ) {
        db.runInTransaction(() -> {
            transactionDao.deleteAllSync();
            loanDao.deleteAllSync();
            accountDao.deleteAllSync();
            for (AccountEntity a : accounts) {
                accountDao.insert(a);
            }
            for (TransactionEntity t : transactions) {
                transactionDao.insert(t);
            }
            for (LoanReceivableEntity l : loans) {
                loanDao.insert(l);
            }
        });
    }

    public void appendTransactionsSync(@NonNull List<TransactionEntity> imported) {
        db.runInTransaction(() -> {
            for (TransactionEntity tx : imported) {
                AccountEntity source = accountDao.findByIdSync(tx.accountId);
                if (source == null) continue;
                switch (tx.type) {
                    case EXPENSE -> accountDao.adjustBalanceSync(
                            source.id, source.isLiability() ? tx.amountMinorUnits : -tx.amountMinorUnits
                    );
                    case INCOME -> accountDao.adjustBalanceSync(
                            source.id, source.isLiability() ? -tx.amountMinorUnits : tx.amountMinorUnits
                    );
                    case TRANSFER -> {
                        if (tx.toAccountId != null) {
                            AccountEntity target = accountDao.findByIdSync(tx.toAccountId);
                            if (target != null) {
                                accountDao.adjustBalanceSync(
                                        source.id, source.isLiability() ? tx.amountMinorUnits : -tx.amountMinorUnits
                                );
                                accountDao.adjustBalanceSync(
                                        target.id, target.isLiability() ? -tx.amountMinorUnits : tx.amountMinorUnits
                                );
                            }
                        }
                    }
                }
                transactionDao.insert(tx);
            }
        });
    }
}
