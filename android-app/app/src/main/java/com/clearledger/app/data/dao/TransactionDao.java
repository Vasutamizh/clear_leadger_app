package com.clearledger.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.clearledger.app.data.entity.TransactionEntity;
import java.util.List;

@Dao
public interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY occurredAtEpochMs DESC, id DESC")
    LiveData<List<TransactionEntity>> observeAll();

    @Query("SELECT * FROM transactions ORDER BY occurredAtEpochMs DESC, id DESC")
    List<TransactionEntity> getAllSync();

    @Insert
    long insert(TransactionEntity tx);

    @Update
    void update(TransactionEntity tx);

    @Delete
    void delete(TransactionEntity tx);

    @Query("SELECT * FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId ORDER BY occurredAtEpochMs DESC, id DESC")
    List<TransactionEntity> getForAccountSync(long accountId);

    @Query("DELETE FROM transactions WHERE toAccountId = :accountId")
    void deleteByToAccountIdSync(long accountId);

    @Query("DELETE FROM transactions")
    void deleteAllSync();
}

