package com.clearledger.app.data.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import com.clearledger.app.model.TransactionType;

@Entity(
        tableName = "transactions",
        foreignKeys = {
                @ForeignKey(
                        entity = AccountEntity.class,
                        parentColumns = "id",
                        childColumns = "accountId",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = AccountEntity.class,
                        parentColumns = "id",
                        childColumns = "toAccountId",
                        onDelete = ForeignKey.SET_NULL
                )
        },
        indices = {
                @Index("accountId"),
                @Index("toAccountId"),
                @Index("occurredAtEpochMs")
        }
)
public class TransactionEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public TransactionType type = TransactionType.EXPENSE;

    public long amountMinorUnits;

    public long accountId;

    @Nullable
    public Long toAccountId;

    @NonNull
    public String category = "";

    @NonNull
    public String note = "";

    public long occurredAtEpochMs;

    public TransactionEntity() {}

    public TransactionEntity(
            @NonNull TransactionType type,
            long amountMinorUnits,
            long accountId,
            @Nullable Long toAccountId,
            @NonNull String category,
            @NonNull String note,
            long occurredAtEpochMs
    ) {
        this.type = type;
        this.amountMinorUnits = amountMinorUnits;
        this.accountId = accountId;
        this.toAccountId = toAccountId;
        this.category = category;
        this.note = note;
        this.occurredAtEpochMs = occurredAtEpochMs;
    }
}
