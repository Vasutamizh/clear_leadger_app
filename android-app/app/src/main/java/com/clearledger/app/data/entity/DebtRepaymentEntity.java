package com.clearledger.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "debt_repayments",
        foreignKeys = {
                @ForeignKey(
                        entity = LoanReceivableEntity.class,
                        parentColumns = "id",
                        childColumns = "loanReceivableId",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = { @Index("loanReceivableId") }
)
public class DebtRepaymentEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public long loanReceivableId;

    public long amountMinorUnits;

    public long accountId;

    public long paidAtEpochMs;

    @NonNull
    public String note = "";

    public DebtRepaymentEntity() {}

    public DebtRepaymentEntity(
            long loanReceivableId,
            long amountMinorUnits,
            long accountId,
            long paidAtEpochMs,
            @NonNull String note
    ) {
        this.loanReceivableId = loanReceivableId;
        this.amountMinorUnits = amountMinorUnits;
        this.accountId = accountId;
        this.paidAtEpochMs = paidAtEpochMs;
        this.note = note;
    }
}
