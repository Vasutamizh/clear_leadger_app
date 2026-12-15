package com.clearledger.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.clearledger.app.data.entity.AccountEntity;
import java.util.List;

@Dao
public interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY type ASC, name ASC")
    LiveData<List<AccountEntity>> observeAll();

    @Query("SELECT * FROM accounts ORDER BY type ASC, name ASC")
    List<AccountEntity> getAllSync();

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    AccountEntity findByIdSync(long id);

    @Query("SELECT * FROM accounts WHERE name = :name LIMIT 1")
    AccountEntity findByNameSync(String name);

    @Insert
    long insert(AccountEntity account);

    @Update
    void update(AccountEntity account);

    @Delete
    void delete(AccountEntity account);

    @Query("UPDATE accounts SET balanceMinorUnits = balanceMinorUnits + :deltaMinorUnits WHERE id = :accountId")
    void adjustBalanceSync(long accountId, long deltaMinorUnits);

    @Query("DELETE FROM accounts")
    void deleteAllSync();
}
