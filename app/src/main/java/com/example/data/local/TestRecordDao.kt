package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TestRecordDao {
    @Query("SELECT * FROM test_records ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TestRecordEntity>>

    @Query("SELECT * FROM test_records WHERE category = :category ORDER BY timestampMs DESC")
    fun observeByCategory(category: String): Flow<List<TestRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: TestRecordEntity): Long

    @Query("DELETE FROM test_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM test_records")
    suspend fun clearAll()
}
