package com.example.data.model

import com.example.data.local.entity.MedicationEntity
import com.example.data.local.entity.ScheduleTimeEntity

data class MedicationWithSchedules(
    val medication: MedicationEntity,
    val schedules: List<ScheduleTimeEntity>
) {
    val sortedTimes: List<AppTime>
        get() = schedules.map { AppTime.fromString(it.timeString) }.sorted()

    val sortedScheduleEntities: List<ScheduleTimeEntity>
        get() = schedules.sortedBy { it.minutesOfDay }
}

data class ScheduledDoseUi(
    val medication: MedicationEntity,
    val scheduleTime: String,
    val minutesOfDay: Int,
    val dateIso: String,
    val status: IntakeStatus,
    val actionTimestamp: Long?
) {
    val uniqueKey: String
        get() = "${medication.id}_${dateIso}_$scheduleTime"

    val timeFormatted: String
        get() = AppTime.fromString(scheduleTime).formatFr()
}

data class DayAdherenceSummary(
    val date: AppDate,
    val totalPlanned: Int,
    val takenCount: Int,
    val skippedCount: Int,
    val missedCount: Int
) {
    val hasAnyPlanned: Boolean get() = totalPlanned > 0
    val isAllTaken: Boolean get() = totalPlanned > 0 && takenCount == totalPlanned
}

data class AppSettings(
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val snoozeMinutes: Int = 10,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val batteryHintDismissed: Boolean = false,
    val onboardingCompleted: Boolean = false
)

data class ReliabilityStatus(
    val notificationsGranted: Boolean,
    val exactAlarmsGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val needsNotificationPermissionApi: Boolean,
    val needsExactAlarmPermissionApi: Boolean
) {
    val allOptimal: Boolean
        get() = notificationsGranted && exactAlarmsGranted && batteryOptimizationIgnored
}
