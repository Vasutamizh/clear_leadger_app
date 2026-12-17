package com.clearledger.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "trash_entries",
        indices = {
                @Index("expiresAtEpochMs"),
                @Index("deletedAtEpochMs")
        }
)
public class TrashEntryEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    /** "TRANSACTION", "ACCOUNT", or "LOAN" */
    @NonNull
    public String entityType = "TRANSACTION";

    @NonNull
    public String title = "";

    @NonNull
    public String subtitle = "";

    public long amountMinorUnits;

    @NonNull
    public String currencyCode = "USD";

    @NonNull
    public String payloadJson = "{}";

    public long deletedAtEpochMs;

    public long expiresAtEpochMs;

    public TrashEntryEntity() {}

    public TrashEntryEntity(
            @NonNull String entityType,
            @NonNull String title,
            @NonNull String subtitle,
            long amountMinorUnits,
            @NonNull String currencyCode,
            @NonNull String payloadJson,
            long deletedAtEpochMs,
            long expiresAtEpochMs
    ) {
        this.entityType = entityType;
        this.title = title;
        this.subtitle = subtitle;
        this.amountMinorUnits = amountMinorUnits;
        this.currencyCode = currencyCode;
        this.payloadJson = payloadJson;
        this.deletedAtEpochMs = deletedAtEpochMs;
        this.expiresAtEpochMs = expiresAtEpochMs;
    }
}
