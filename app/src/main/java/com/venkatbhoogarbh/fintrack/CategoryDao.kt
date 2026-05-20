package com.venkatbhoogarbh.CipherTrack

import androidx.room.*

import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories")
    fun getAllOnce(): List<Category>

    @Query("SELECT * FROM categories")
    fun getAll(): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE type = :type")
    fun getByType(type: CategoryType): List<Category>

    @Insert
    fun insert(category: Category): Long

    @Insert
    fun insertAll(categories: List<Category>)

    @Query("DELETE FROM categories")
    fun deleteAll()

    @Delete
    fun delete(category: Category)

    @Update
    fun update(category: Category)
}
