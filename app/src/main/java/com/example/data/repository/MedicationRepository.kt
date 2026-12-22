package com.example.data.repository

import com.example.data.local.dao.IntakeLogDao
import com.example.data.local.dao.MedicationDao
import com.example.data.local.entity.IntakeLogEntity
import com.example.data.local.entity.MedicationEntity
import com.example.data.local.entity.ScheduleTimeEntity
import com.example.data.model.AppDate
import com.example.data.model.AppTime
import com.example.data.model.DayAdherenceSummary
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationWithSchedules
import com.example.data.model.ScheduledDoseUi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class MedicationRepository(
    private val medicationDao: MedicationDao,
    private val intakeLogDao: IntakeLogDao
) {
    val allMedications: Flow<List<MedicationWithSchedules>> =
        medicationDao.observeAllWithSchedules().map { list ->
            list.map { MedicationWithSchedules(it.medication, it.schedules) }
        }

    suspend fun getActiveMedicationsOnce(): List<MedicationWithSchedules> {
        return medicationDao.getActiveWithSchedulesOnce()
            .map { MedicationWithSchedules(it.medication, it.schedules) }
    }

    suspend fun getMedicationById(id: Long): MedicationWithSchedules? {
        return medicationDao.getByIdWithSchedules(id)
            ?.let { MedicationWithSchedules(it.medication, it.schedules) }
    }

    suspend fun getAllMedicationsOnce(): List<MedicationWithSchedules> {
        return medicationDao.getAllWithSchedulesOnce()
            .map { MedicationWithSchedules(it.medication, it.schedules) }
    }

    suspend fun getBySyncId(syncId: String): MedicationWithSchedules? {
        if (syncId.isBlank()) return null
        return medicationDao.getBySyncIdWithSchedules(syncId)
            ?.let { MedicationWithSchedules(it.medication, it.schedules) }
    }

    suspend fun ensureSyncId(medicationId: Long): String {
        val existing = medicationDao.getByIdWithSchedules(medicationId)?.medication?.syncId
        if (!existing.isNullOrBlank()) return existing
        val generated = java.util.UUID.randomUUID().toString()
        medicationDao.updateSyncId(medicationId, generated)
        return generated
    }

    suspend fun setSyncId(medicationId: Long, syncId: String) {
        medicationDao.updateSyncId(medicationId, syncId)
    }

    suspend fun saveMedication(
        medication: MedicationEntity,
        times: List<AppTime>
    ): Long {
        val cleanTimes = times.distinct().sorted()
        val withSyncId = if (medication.syncId.isBlank()) {
            medication.copy(syncId = java.util.UUID.randomUUID().toString())
        } else {
            medication
        }
        val id = if (withSyncId.id == 0L) {
            medicationDao.insertMedication(withSyncId)
        } else {
            medicationDao.updateMedication(withSyncId)
            medicationDao.deleteSchedulesForMedication(withSyncId.id)
            withSyncId.id
        }
        val entities = cleanTimes.map { time ->
            ScheduleTimeEntity(
                medicationId = id,
                timeString = time.format(),
                minutesOfDay = time.minutesOfDay()
            )
        }
        medicationDao.insertSchedules(entities)
        return id
    }

    suspend fun deleteMedication(id: Long) {
        medicationDao.deleteMedicationById(id)
    }

    suspend fun setMedicationActive(id: Long, isActive: Boolean) {
        medicationDao.setMedicationActive(id, isActive)
    }

    suspend fun getAllLogsOnce(): List<IntakeLogEntity> = intakeLogDao.getAllLogsOnce()

    suspend fun recordIntake(
        medicationId: Long,
        dateIso: String,
        scheduleTime: String,
        status: IntakeStatus
    ) {
        if (status == IntakeStatus.PENDING) {
            intakeLogDao.deleteLog(medicationId, dateIso, scheduleTime)
        } else {
            val existing = intakeLogDao.getLog(medicationId, dateIso, scheduleTime)
            val entity = IntakeLogEntity(
                id = existing?.id ?: 0L,
                medicationId = medicationId,
                scheduledDateIso = dateIso,
                scheduleTime = scheduleTime,
                status = status,
                actionTimestamp = System.currentTimeMillis()
            )
            intakeLogDao.upsertLog(entity)
        }
    }

    suspend fun recordIntakeFromCloud(
        medicationId: Long,
        dateIso: String,
        scheduleTime: String,
        status: IntakeStatus,
        actionTimestamp: Long
    ) {
        val existing = intakeLogDao.getLog(medicationId, dateIso, scheduleTime)
        if (existing != null && existing.actionTimestamp >= actionTimestamp) return
        intakeLogDao.upsertLog(
            IntakeLogEntity(
                id = existing?.id ?: 0L,
                medicationId = medicationId,
                scheduledDateIso = dateIso,
                scheduleTime = scheduleTime,
                status = status,
                actionTimestamp = actionTimestamp
            )
        )
    }

    suspend fun clearAllLocalData() {
        intakeLogDao.deleteAllLogs()
        medicationDao.deleteAllMedications()
    }

    suspend fun getIntakeStatus(
        medicationId: Long,
        dateIso: String,
        scheduleTime: String
    ): IntakeStatus? {
        return intakeLogDao.getLog(medicationId, dateIso, scheduleTime)?.status
    }

    /**
     * Marks a dose as MISSED in Room only if no final action (TAKEN / SKIPPED / MISSED) exists yet.
     */
    suspend fun markMissedIfUnhandled(
        medicationId: Long,
        dateIso: String,
        scheduleTime: String
    ): Boolean {
        val existing = intakeLogDao.getLog(medicationId, dateIso, scheduleTime)
        if (existing != null) return false
        intakeLogDao.upsertLog(
            IntakeLogEntity(
                medicationId = medicationId,
                scheduledDateIso = dateIso,
                scheduleTime = scheduleTime,
                status = IntakeStatus.MISSED,
                actionTimestamp = System.currentTimeMillis()
            )
        )
        return true
    }

    fun observeDosesForDate(date: AppDate): Flow<List<ScheduledDoseUi>> {
        val dateIso = date.toIso()
        return combine(
            allMedications,
            intakeLogDao.observeLogsForDate(dateIso)
        ) { meds, logs ->
            val logMap = logs.associateBy { "${it.medicationId}_${it.scheduleTime}" }
            buildDosesForDate(date, meds, logMap)
        }
    }

    fun observeMonthAdherence(monthAnchor: AppDate): Flow<Map<String, DayAdherenceSummary>> {
        val firstDay = monthAnchor.firstOfMonth()
        val lastDay = AppDate(firstDay.year, firstDay.month, firstDay.daysInMonth())
        return combine(
            allMedications,
            intakeLogDao.observeLogsInRange(firstDay.toIso(), lastDay.toIso())
        ) { meds, logs ->
            val logsByDate = logs.groupBy { it.scheduledDateIso }
            val result = mutableMapOf<String, DayAdherenceSummary>()
            val totalDays = firstDay.daysInMonth()
            for (d in 1..totalDays) {
                val date = AppDate(firstDay.year, firstDay.month, d)
                val iso = date.toIso()
                val dayLogs = logsByDate[iso].orEmpty()
                    .associateBy { "${it.medicationId}_${it.scheduleTime}" }
                val doses = buildDosesForDate(date, meds, dayLogs)
                result[iso] = DayAdherenceSummary(
                    date = date,
                    totalPlanned = doses.size,
                    takenCount = doses.count { it.status == IntakeStatus.TAKEN },
                    skippedCount = doses.count { it.status == IntakeStatus.SKIPPED },
                    missedCount = doses.count { it.status == IntakeStatus.MISSED }
                )
            }
            result
        }
    }

    private fun buildDosesForDate(
        date: AppDate,
        meds: List<MedicationWithSchedules>,
        logMap: Map<String, IntakeLogEntity>
    ): List<ScheduledDoseUi> {
        val today = AppDate.today()
        val nowMinutes = AppTime.now().minutesOfDay()
        val dateIso = date.toIso()

        return meds
            .filter { it.medication.isActive || hasLogOnDate(it.medication.id, logMap) }
            .filter { it.medication.isScheduledOn(date) }
            .flatMap { item ->
                val sortedSchedules = item.sortedScheduleEntities
                sortedSchedules.mapIndexed { idx, schedule ->
                    val log = logMap["${item.medication.id}_${schedule.timeString}"]
                    val nextDoseTodayMinutes = sortedSchedules.getOrNull(idx + 1)?.minutesOfDay
                    val resolvedStatus = when {
                        log != null -> log.status
                        date < today -> IntakeStatus.MISSED
                        date == today && nextDoseTodayMinutes != null && nowMinutes >= nextDoseTodayMinutes -> IntakeStatus.MISSED
                        else -> IntakeStatus.PENDING
                    }
                    ScheduledDoseUi(
                        medication = item.medication,
                        scheduleTime = schedule.timeString,
                        minutesOfDay = schedule.minutesOfDay,
                        dateIso = dateIso,
                        status = resolvedStatus,
                        actionTimestamp = log?.actionTimestamp
                    )
                }
            }
            .sortedWith(compareBy<ScheduledDoseUi> { it.minutesOfDay }.thenBy { it.medication.name.lowercase() })
    }

    private fun hasLogOnDate(medicationId: Long, logMap: Map<String, IntakeLogEntity>): Boolean {
        val prefix = "${medicationId}_"
        return logMap.keys.any { it.startsWith(prefix) }
    }

    companion object {
        /** Grace window before an unconfirmed dose today is considered missed. */
        const val MISSED_GRACE_MINUTES = 60
    }
}
