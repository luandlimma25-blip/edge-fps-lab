package com.example.data

import com.example.data.local.TestRecordDao
import com.example.data.local.TestRecordEntity
import kotlinx.coroutines.flow.Flow

class LabRepository(private val dao: TestRecordDao) {
    val allRecords: Flow<List<TestRecordEntity>> = dao.observeAll()

    suspend fun saveRecord(record: TestRecordEntity): Long = dao.insert(record)

    suspend fun deleteRecord(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
