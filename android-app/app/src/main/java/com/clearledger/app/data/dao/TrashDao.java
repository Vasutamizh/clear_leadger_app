package com.clearledger.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import com.clearledger.app.data.entity.TrashEntryEntity;
import java.util.List;

@Dao
public interface TrashDao {
    @Query("SELECT * FROM trash_entries ORDER BY deletedAtEpochMs DESC, id DESC")
    LiveData<List<TrashEntryEntity>> observeAll();

    @Query("SELECT * FROM trash_entries ORDER BY deletedAtEpochMs DESC, id DESC")
    List<TrashEntryEntity> getAllSync();

    @Query("SELECT * FROM trash_entries WHERE id = :id LIMIT 1")
    TrashEntryEntity findByIdSync(long id);

    @Insert
    long insert(TrashEntryEntity entry);

    @Delete
    void delete(TrashEntryEntity entry);

    @Query("DELETE FROM trash_entries WHERE expiresAtEpochMs <= :nowEpochMs")
    void deleteExpiredSync(long nowEpochMs);

    @Query("DELETE FROM trash_entries")
    void deleteAllSync();
}
