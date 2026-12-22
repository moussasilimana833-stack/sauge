package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.IntakeLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IntakeLogDao {
    @Query("SELECT * FROM intake_logs WHERE scheduledDateIso = :dateIso")
    fun observeLogsForDate(dateIso: String): Flow<List<IntakeLogEntity>>

    @Query("SELECT * FROM intake_logs WHERE scheduledDateIso BETWEEN :startIso AND :endIso")
    fun observeLogsInRange(startIso: String, endIso: String): Flow<List<IntakeLogEntity>>

    @Query("SELECT * FROM intake_logs WHERE scheduledDateIso = :dateIso AND medicationId = :medicationId AND scheduleTime = :scheduleTime LIMIT 1")
    suspend fun getLog(medicationId: Long, dateIso: String, scheduleTime: String): IntakeLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: IntakeLogEntity)

    @Query("SELECT * FROM intake_logs")
    suspend fun getAllLogsOnce(): List<IntakeLogEntity>

    @Query("DELETE FROM intake_logs")
    suspend fun deleteAllLogs()

    @Query("DELETE FROM intake_logs WHERE medicationId = :medicationId AND scheduledDateIso = :dateIso AND scheduleTime = :scheduleTime")
    suspend fun deleteLog(medicationId: Long, dateIso: String, scheduleTime: String)
}
