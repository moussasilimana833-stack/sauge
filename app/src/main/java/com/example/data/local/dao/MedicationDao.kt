package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.MedicationEntity
import com.example.data.local.entity.ScheduleTimeEntity
import kotlinx.coroutines.flow.Flow

data class MedicationRelation(
    @Embedded val medication: MedicationEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "medicationId"
    )
    val schedules: List<ScheduleTimeEntity>
)

@Dao
interface MedicationDao {
    @Transaction
    @Query("SELECT * FROM medications ORDER BY isActive DESC, name COLLATE NOCASE ASC")
    fun observeAllWithSchedules(): Flow<List<MedicationRelation>>

    @Transaction
    @Query("SELECT * FROM medications WHERE isActive = 1")
    suspend fun getActiveWithSchedulesOnce(): List<MedicationRelation>

    @Transaction
    @Query("SELECT * FROM medications WHERE id = :id")
    suspend fun getByIdWithSchedules(id: Long): MedicationRelation?

    @Transaction
    @Query("SELECT * FROM medications")
    suspend fun getAllWithSchedulesOnce(): List<MedicationRelation>

    @Transaction
    @Query("SELECT * FROM medications WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncIdWithSchedules(syncId: String): MedicationRelation?

    @Query("UPDATE medications SET syncId = :syncId WHERE id = :id")
    suspend fun updateSyncId(id: Long, syncId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedication(medication: MedicationEntity): Long

    @Update
    suspend fun updateMedication(medication: MedicationEntity)

    @Delete
    suspend fun deleteMedication(medication: MedicationEntity)

    @Query("DELETE FROM medications WHERE id = :id")
    suspend fun deleteMedicationById(id: Long)

    @Query("DELETE FROM medications")
    suspend fun deleteAllMedications()

    @Query("UPDATE medications SET isActive = :isActive WHERE id = :id")
    suspend fun setMedicationActive(id: Long, isActive: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedules(schedules: List<ScheduleTimeEntity>)

    @Query("DELETE FROM schedule_times WHERE medicationId = :medicationId")
    suspend fun deleteSchedulesForMedication(medicationId: Long)
}
