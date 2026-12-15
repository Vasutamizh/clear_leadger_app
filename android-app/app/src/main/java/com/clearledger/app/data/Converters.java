package com.clearledger.app.data;

import androidx.room.TypeConverter;
import com.clearledger.app.model.AccountType;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.DebtStatus;
import com.clearledger.app.model.TransactionType;

public final class Converters {
    private Converters() {}

    @TypeConverter
    public static String fromAccountType(AccountType type) {
        return type == null ? AccountType.ASSET_BANK.name() : type.name();
    }

    @TypeConverter
    public static AccountType toAccountType(String value) {
        return value == null ? AccountType.ASSET_BANK : AccountType.valueOf(value);
    }

    @TypeConverter
    public static String fromTransactionType(TransactionType type) {
        return type == null ? TransactionType.EXPENSE.name() : type.name();
    }

    @TypeConverter
    public static TransactionType toTransactionType(String value) {
        return value == null ? TransactionType.EXPENSE : TransactionType.valueOf(value);
    }

    @TypeConverter
    public static String fromDebtDirection(DebtDirection direction) {
        return direction == null ? DebtDirection.RECEIVABLE.name() : direction.name();
    }

    @TypeConverter
    public static DebtDirection toDebtDirection(String value) {
        return value == null ? DebtDirection.RECEIVABLE : DebtDirection.valueOf(value);
    }

    @TypeConverter
    public static String fromDebtStatus(DebtStatus status) {
        return status == null ? DebtStatus.OPEN.name() : status.name();
    }

    @TypeConverter
    public static DebtStatus toDebtStatus(String value) {
        return value == null ? DebtStatus.OPEN : DebtStatus.valueOf(value);
    }
}
