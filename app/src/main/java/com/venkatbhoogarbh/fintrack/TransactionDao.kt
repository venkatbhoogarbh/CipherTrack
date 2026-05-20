package com.venkatbhoogarbh.CipherTrack

import androidx.room.*

import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions")
    fun getAllOnce(): List<Transaction>

    @Query("SELECT * FROM transactions")
    fun getAll(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE parentId IS NULL")
    fun getParentTransactions(): List<Transaction>

    @Query("SELECT * FROM transactions WHERE parentId = :parentId")
    fun getSubTransactions(parentId: Int): List<Transaction>

    @Query("SELECT * FROM transactions WHERE parentId IS NULL AND (LOWER(title) LIKE LOWER(:query) OR LOWER(description) LIKE LOWER(:query))")
    fun searchTransactions(query: String): List<Transaction>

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