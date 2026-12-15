package com.clearledger.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.model.AccountType;

@Entity(tableName = "accounts")
public class AccountEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String name = "";

    @NonNull
    public AccountType type = AccountType.ASSET_BANK;

    @NonNull
    public String currencyCode = BuildConfig.DEFAULT_CURRENCY;

    /**
     * Stored in minor units (e.g., cents/paise) to avoid floating-point drift.
     * For asset accounts: positive balance represents available funds.
     * For liability accounts: positive balance represents amount owed.
     */
    public long balanceMinorUnits;

    @NonNull
    public String institution = "";

    public long createdAtEpochMs;

    public AccountEntity() {}

    public AccountEntity(
            @NonNull String name,
            @NonNull AccountType type,
            @NonNull String currencyCode,
            long balanceMinorUnits,
            @NonNull String institution,
            long createdAtEpochMs
    ) {
        this.name = name;
        this.type = type;
        this.currencyCode = currencyCode;
        this.balanceMinorUnits = balanceMinorUnits;
        this.institution = institution;
        this.createdAtEpochMs = createdAtEpochMs;
    }

    public boolean isLiability() {
        return type.isLiability();
    }
}
