package com.clearledger.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.clearledger.app.data.entity.DebtRepaymentEntity;
import com.clearledger.app.data.entity.LoanReceivableEntity;
import java.util.List;

@Dao
public interface LoanReceivableDao {
    @Query("SELECT * FROM loans_receivables ORDER BY dueAtEpochMs ASC, id DESC")
    LiveData<List<LoanReceivableEntity>> observeAll();

    @Query("SELECT * FROM loans_receivables ORDER BY dueAtEpochMs ASC, id DESC")
    List<LoanReceivableEntity> getAllSync();

    @Query("SELECT * FROM loans_receivables WHERE id = :id LIMIT 1")
    LoanReceivableEntity findByIdSync(long id);

    @Insert
    long insert(LoanReceivableEntity entity);

    @Update
    void update(LoanReceivableEntity entity);

    @Delete
    void delete(LoanReceivableEntity entity);

    @Insert
    long insertRepayment(DebtRepaymentEntity repayment);

    @Query("SELECT * FROM debt_repayments WHERE loanReceivableId = :loanId ORDER BY paidAtEpochMs DESC")
    LiveData<List<DebtRepaymentEntity>> observeRepaymentsForLoan(long loanId);

    @Query("DELETE FROM loans_receivables")
    void deleteAllSync();
}
