package com.aboshehab.callrecorder.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CallRecordDao {
    @Query("SELECT * FROM call_records ORDER BY timestamp DESC")
    fun getAllCalls(): Flow<List<CallRecordEntity>>

    @Query("SELECT * FROM call_records WHERE recordingPath IS NOT NULL ORDER BY timestamp DESC")
    fun getAllRecordings(): Flow<List<CallRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: CallRecordEntity): Long

    @Delete
    suspend fun delete(record: CallRecordEntity)

    @Query("UPDATE call_records SET recordingPath = NULL, fileSizeBytes = 0 WHERE id = :id")
    suspend fun clearRecording(id: Long)
}
