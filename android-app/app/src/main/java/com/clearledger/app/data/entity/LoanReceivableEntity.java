package com.clearledger.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;
import com.clearledger.app.model.DebtDirection;
import com.clearledger.app.model.DebtStatus;

@Entity(tableName = "loans_receivables")
public class LoanReceivableEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public DebtDirection direction = DebtDirection.RECEIVABLE;

    @NonNull
    public String counterpartyName = "";

    public long principalMinorUnits;

    public long remainingMinorUnits;

    /** Annual interest rate in basis points (e.g., 650 = 6.50% APR). */
    public int interestRateBps;

    public long dueAtEpochMs;

    public long linkedAccountId;

    @NonNull
    public DebtStatus status = DebtStatus.OPEN;

    @NonNull
    public String note = "";

    public long createdAtEpochMs;

    public LoanReceivableEntity() {}

    public LoanReceivableEntity(
            @NonNull DebtDirection direction,
            @NonNull String counterpartyName,
            long principalMinorUnits,
            long remainingMinorUnits,
            int interestRateBps,
            long dueAtEpochMs,
            long linkedAccountId,
            @NonNull DebtStatus status,
            @NonNull String note,
            long createdAtEpochMs
    ) {
        this.direction = direction;
        this.counterpartyName = counterpartyName;
        this.principalMinorUnits = principalMinorUnits;
        this.remainingMinorUnits = remainingMinorUnits;
        this.interestRateBps = interestRateBps;
        this.dueAtEpochMs = dueAtEpochMs;
        this.linkedAccountId = linkedAccountId;
        this.status = status;
        this.note = note;
        this.createdAtEpochMs = createdAtEpochMs;
    }
}
