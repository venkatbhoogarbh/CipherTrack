package com.venkatbhoogarbh.CipherTrack

import androidx.room.*

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions")
    fun getAll(): List<Transaction>

    @Insert
    fun insert(transaction: Transaction)

    @Query("DELETE FROM transactions")
    fun deleteAll()

    @Insert
    fun insertAll(transactions: List<Transaction>)

    @Delete
    fun delete(transaction: Transaction)

    @Update
    fun update(transaction: Transaction)
}