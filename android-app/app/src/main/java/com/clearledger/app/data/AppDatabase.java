package com.clearledger.app.data;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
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
import com.clearledger.app.model.AccountType;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.DebtStatus;
import com.clearledger.app.model.TransactionType;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(
        entities = {
                AccountEntity.class,
                TransactionEntity.class,
                LoanReceivableEntity.class,
                DebtRepaymentEntity.class,
                TrashEntryEntity.class
        },
        version = 2,
        exportSchema = true
)
@TypeConverters({ Converters.class })
public abstract class AppDatabase extends RoomDatabase {

    private static volatile AppDatabase INSTANCE;
    public static final ExecutorService WRITE_EXECUTOR = Executors.newFixedThreadPool(4);

    public abstract AccountDao accountDao();
    public abstract TransactionDao transactionDao();
    public abstract LoanReceivableDao loanReceivableDao();
    public abstract TrashDao trashDao();

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `trash_entries` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`entityType` TEXT NOT NULL, "
                    + "`title` TEXT NOT NULL, "
                    + "`subtitle` TEXT NOT NULL, "
                    + "`amountMinorUnits` INTEGER NOT NULL, "
                    + "`currencyCode` TEXT NOT NULL, "
                    + "`payloadJson` TEXT NOT NULL, "
                    + "`deletedAtEpochMs` INTEGER NOT NULL, "
                    + "`expiresAtEpochMs` INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_trash_entries_expiresAtEpochMs` ON `trash_entries` (`expiresAtEpochMs`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_trash_entries_deletedAtEpochMs` ON `trash_entries` (`deletedAtEpochMs`)");
        }
    };

    public static AppDatabase getInstance(@NonNull Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    BuildConfig.DB_NAME
                            )
                            .addMigrations(MIGRATION_1_2)
                            .addCallback(seedCallback(context.getApplicationContext()))
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    private static Callback seedCallback(Context appContext) {
        return new Callback() {
            @Override
            public void onCreate(@NonNull SupportSQLiteDatabase db) {
                super.onCreate(db);
                if (!BuildConfig.SEED_DEMO_DATA) {
                    return;
                }
                WRITE_EXECUTOR.execute(() -> seedDemoDataSync(getInstance(appContext)));
            }

            @Override
            public void onOpen(@NonNull SupportSQLiteDatabase db) {
                super.onOpen(db);
                WRITE_EXECUTOR.execute(() -> getInstance(appContext).trashDao().deleteExpiredSync(System.currentTimeMillis()));
            }
        };
    }

    public static void seedDemoDataSync(@NonNull AppDatabase database) {
        AccountDao accountDao = database.accountDao();
        TransactionDao txDao = database.transactionDao();
        LoanReceivableDao loanDao = database.loanReceivableDao();

        long now = System.currentTimeMillis();
        long dayMs = 86_400_000L;
        String defaultCurrency = BuildConfig.DEFAULT_CURRENCY;

        long checkingId = accountDao.insert(new AccountEntity(
                "Primary Checking", AccountType.ASSET_BANK, defaultCurrency, 485_000L, "First National Bank", now
        ));
        long cashId = accountDao.insert(new AccountEntity(
                "Wallet Cash", AccountType.ASSET_CASH, defaultCurrency, 32_500L, "Physical Wallet", now
        ));
        long savingsId = accountDao.insert(new AccountEntity(
                "High-Yield Reserve", AccountType.ASSET_INVESTMENT, defaultCurrency, 1_650_000L, "Treasury Savings", now
        ));
        long cardId = accountDao.insert(new AccountEntity(
                "Sapphire Credit Card", AccountType.LIABILITY_CREDIT_CARD, defaultCurrency, 94_000L, "Chase Card", now
        ));

        txDao.insert(new TransactionEntity(
                TransactionType.INCOME, 420_000L, checkingId, null, "Salary", "Monthly payroll deposit", now - 5 * dayMs
        ));
        txDao.insert(new TransactionEntity(
                TransactionType.EXPENSE, 12_850L, cardId, null, "Groceries", "Fresh market weekly run", now - 2 * dayMs
        ));
        txDao.insert(new TransactionEntity(
                TransactionType.EXPENSE, 4_200L, cashId, null, "Dining", "Lunch with client", now - dayMs
        ));
        txDao.insert(new TransactionEntity(
                TransactionType.TRANSFER, 60_000L, checkingId, cardId, "Card Payoff", "Monthly statement payment", now - dayMs
        ));
        txDao.insert(new TransactionEntity(
                TransactionType.TRANSFER, 100_000L, checkingId, savingsId, "Savings", "Automated reserve transfer", now
        ));

        loanDao.insert(new LoanReceivableEntity(
                DebtDirection.RECEIVABLE,
                "Arjun Mehta",
                150_000L,
                75_000L,
                0,
                now + 12 * dayMs,
                checkingId,
                DebtStatus.PARTIAL,
                "Shared studio equipment advance",
                now - 18 * dayMs
        ));
        loanDao.insert(new LoanReceivableEntity(
                DebtDirection.LOAN_PAYABLE,
                "Civic Credit Auto Loan",
                1_200_000L,
                840_000L,
                525,
                now + 24 * dayMs,
                checkingId,
                DebtStatus.PARTIAL,
                "36-month vehicle financing",
                now - 90 * dayMs
        ));
    }
}
