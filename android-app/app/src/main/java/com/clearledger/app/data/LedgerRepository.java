package com.clearledger.app.data;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import com.clearledger.app.data.dao.AccountDao;
import com.clearledger.app.data.dao.LoanReceivableDao;
import com.clearledger.app.data.dao.TransactionDao;
import com.clearledger.app.data.entity.AccountEntity;
import com.clearledger.app.data.entity.DebtRepaymentEntity;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import com.clearledger.app.data.entity.TransactionEntity;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.DebtStatus;
import com.clearledger.app.model.TransactionType;
import java.util.List;

public class LedgerRepository {

    private final AppDatabase db;
    private final AccountDao accountDao;
    private final TransactionDao transactionDao;
    private final LoanReceivableDao loanDao;

    public LedgerRepository(@NonNull Context context) {
        this.db = AppDatabase.getInstance(context);
        this.accountDao = db.accountDao();
        this.transactionDao = db.transactionDao();
        this.loanDao = db.loanReceivableDao();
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

    public void addAccount(@NonNull AccountEntity account) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> accountDao.insert(account));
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
            AccountEntity source = accountDao.findByIdSync(accountId);
            if (source == null) {
                throw new IllegalStateException("Source account not found");
            }

            switch (type) {
                case EXPENSE -> {
                    // Expense reduces an asset balance, or increases a liability balance (e.g. credit card)
                    long delta = source.isLiability() ? amountMinorUnits : -amountMinorUnits;
                    accountDao.adjustBalanceSync(source.id, delta);
                }
                case INCOME -> {
                    // Income increases an asset balance, or reduces a liability balance
                    long delta = source.isLiability() ? -amountMinorUnits : amountMinorUnits;
                    accountDao.adjustBalanceSync(source.id, delta);
                }
                case TRANSFER -> {
                    if (toAccountId == null || toAccountId == accountId) {
                        throw new IllegalArgumentException("Transfer requires a distinct destination account");
                    }
                    AccountEntity target = accountDao.findByIdSync(toAccountId);
                    if (target == null) {
                        throw new IllegalStateException("Destination account not found");
                    }
                    // Source: leaving an asset decreases it; borrowing from a liability increases debt
                    long sourceDelta = source.isLiability() ? amountMinorUnits : -amountMinorUnits;
                    // Target: arriving into an asset increases it; paying down a liability reduces debt
                    long targetDelta = target.isLiability() ? -amountMinorUnits : amountMinorUnits;

                    accountDao.adjustBalanceSync(source.id, sourceDelta);
                    accountDao.adjustBalanceSync(target.id, targetDelta);
                }
            }

            transactionDao.insert(new TransactionEntity(
                    type, amountMinorUnits, accountId, toAccountId, category, note, occurredAtEpochMs
            ));
        }));
    }

    public void deleteTransaction(@NonNull TransactionEntity tx) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> db.runInTransaction(() -> {
            AccountEntity source = accountDao.findByIdSync(tx.accountId);
            if (source != null) {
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
            transactionDao.delete(tx);
        }));
    }

    public void addLoanOrReceivable(@NonNull LoanReceivableEntity entity) {
        AppDatabase.WRITE_EXECUTOR.execute(() -> loanDao.insert(entity));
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
