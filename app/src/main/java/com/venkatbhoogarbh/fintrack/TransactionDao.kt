package com.venkatbhoogarbh.CipherTrack

import androidx.room.*

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions")
    fun getAll(): List<Transaction>

    @Query("SELECT * FROM transactions WHERE parentId IS NULL")
    fun getParentTransactions(): List<Transaction>

    @Query("SELECT * FROM transactions WHERE parentId = :parentId")
    fun getSubTransactions(parentId: Int): List<Transaction>

    @Insert
    fun insert(transaction: Transaction): Long

    @Query("DELETE FROM transactions")
    fun deleteAll()

    @Insert
    fun insertAll(transactions: List<Transaction>)

    @Delete
    fun delete(transaction: Transaction)

    @Update
    fun update(transaction: Transaction)
}