package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.MedReminderApp
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationWithSchedules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val medId = intent.getLongExtra(NotificationHelper.EXTRA_MED_ID, -1L)
        val dateIso = intent.getStringExtra(NotificationHelper.EXTRA_DATE_ISO) ?: return
        val timeString = intent.getStringExtra(NotificationHelper.EXTRA_TIME) ?: return
        val nudgeCount = intent.getIntExtra(NotificationHelper.EXTRA_NUDGE_COUNT, 0)
        if (medId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as MedReminderApp
                processAlarm(
                    context = context,
                    app = app,
                    action = action,
                    medId = medId,
                    dateIso = dateIso,
                    timeString = timeString,
                    nudgeCount = nudgeCount,
                    nowMillis = System.currentTimeMillis()
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE_DOSE = "com.example.sauge.ACTION_FIRE_DOSE"
        const val ACTION_FIRE_NUDGE = "com.example.sauge.ACTION_FIRE_NUDGE"
        const val ACTION_FIRE_SNOOZE = "com.example.sauge.ACTION_FIRE_SNOOZE"

        suspend fun processAlarm(
            context: Context,
            app: MedReminderApp,
            action: String,
            medId: Long,
            dateIso: String,
            timeString: String,
            nudgeCount: Int,
            nowMillis: Long
        ) {
            val item = app.medicationRepository.getMedicationById(medId)
            if (item == null || !item.medication.isActive) {
                app.alarmScheduler.cancelAllPendingForDose(medId, dateIso, timeString)
                NotificationHelper.cancelDoseNotification(context, medId, dateIso, timeString)
                return
            }

            when (action) {
                ACTION_FIRE_DOSE -> handleInitialDose(context, app, item, dateIso, timeString, nowMillis)
                ACTION_FIRE_NUDGE -> handleNudgeOrSnooze(
                    context = context,
                    app = app,
                    item = item,
                    dateIso = dateIso,
                    timeString = timeString,
                    nudgeCount = nudgeCount.coerceAtLeast(1),
                    nowMillis = nowMillis
                )
                ACTION_FIRE_SNOOZE -> handleNudgeOrSnooze(
                    context = context,
                    app = app,
                    item = item,
                    dateIso = dateIso,
                    timeString = timeString,
                    nudgeCount = 1,
                    nowMillis = nowMillis
                )
            }
        }

        private suspend fun handleInitialDose(
            context: Context,
            app: MedReminderApp,
            item: MedicationWithSchedules,
            dateIso: String,
            timeString: String,
            nowMillis: Long
        ) {
            val medId = item.medication.id
            val currentDoseMillis = app.alarmScheduler.computeOccurrenceMillis(dateIso, timeString)

            // Safety limit: close any previous unhandled dose(s) of the same medication as MISSED
            // and cancel their lingering nudges/notifications.
            closePreviousUnhandledDoses(
                context = context,
                app = app,
                item = item,
                beforeMillis = currentDoseMillis,
                excludeDateIso = dateIso,
                excludeTime = timeString
            )

            // Always chain the next scheduled occurrence (stops automatically past endDateIso)
            app.alarmScheduler.scheduleNext(item, maxOf(nowMillis, currentDoseMillis))

            val existingStatus = app.medicationRepository.getIntakeStatus(medId, dateIso, timeString)
            if (existingStatus.isFinalized()) {
                app.alarmScheduler.cancelAllPendingForDose(medId, dateIso, timeString)
                NotificationHelper.cancelDoseNotification(context, medId, dateIso, timeString)
                return
            }

            val settings = app.settingsRepository.getSettingsOnce()
            NotificationHelper.showDoseNotification(
                context = context,
                medication = item.medication,
                dateIso = dateIso,
                timeString = timeString,
                settings = settings,
                nudgeCount = 0
            )
            // Chain first 5-minute follow-up nudge via AlarmManager.setAlarmClock()
            app.alarmScheduler.scheduleNudge(
                medicationId = medId,
                dateIso = dateIso,
                timeString = timeString,
                nudgeCount = 1,
                nowMillis = nowMillis
            )
        }

        private suspend fun handleNudgeOrSnooze(
            context: Context,
            app: MedReminderApp,
            item: MedicationWithSchedules,
            dateIso: String,
            timeString: String,
            nudgeCount: Int,
            nowMillis: Long
        ) {
            val medId = item.medication.id
            val existingStatus = app.medicationRepository.getIntakeStatus(medId, dateIso, timeString)
            if (existingStatus.isFinalized()) {
                app.alarmScheduler.cancelAllPendingForDose(medId, dateIso, timeString)
                NotificationHelper.cancelDoseNotification(context, medId, dateIso, timeString)
                return
            }

            // Safety limit: stop nudging and record MISSED once the next dose of the same medication arrives
            val doseMillis = app.alarmScheduler.computeOccurrenceMillis(dateIso, timeString)
            val nextAfterThisDose = app.alarmScheduler.computeNextOccurrence(
                medication = item.medication,
                sortedTimes = item.sortedTimes,
                nowMillis = doseMillis
            )
            val nextDoseArrived = nextAfterThisDose != null && nowMillis >= nextAfterThisDose.first - 1_000L
            val reachedMaxCap = nudgeCount > AlarmScheduler.MAX_NUDGE_COUNT

            if (nextDoseArrived || reachedMaxCap) {
                app.alarmScheduler.cancelAllPendingForDose(medId, dateIso, timeString)
                NotificationHelper.cancelDoseNotification(context, medId, dateIso, timeString)
                app.medicationRepository.markMissedIfUnhandled(medId, dateIso, timeString)
                return
            }

            val settings = app.settingsRepository.getSettingsOnce()
            NotificationHelper.showDoseNotification(
                context = context,
                medication = item.medication,
                dateIso = dateIso,
                timeString = timeString,
                settings = settings,
                nudgeCount = nudgeCount
            )
            // Chain next 5-minute nudge via AlarmManager.setAlarmClock()
            app.alarmScheduler.scheduleNudge(
                medicationId = medId,
                dateIso = dateIso,
                timeString = timeString,
                nudgeCount = nudgeCount + 1,
                nowMillis = nowMillis
            )
        }

        internal suspend fun closePreviousUnhandledDoses(
            context: Context,
            app: MedReminderApp,
            item: MedicationWithSchedules,
            beforeMillis: Long,
            excludeDateIso: String? = null,
            excludeTime: String? = null
        ) {
            val medId = item.medication.id

            // 1. Cancel any active notifications for earlier slots of this medication
            val activeNotifs = NotificationHelper.findActiveNotificationsForMedication(context, medId)
            for (notif in activeNotifs) {
                if (notif.dateIso == excludeDateIso && notif.timeString == excludeTime) continue
                val slotMillis = app.alarmScheduler.computeOccurrenceMillis(notif.dateIso, notif.timeString)
                if (slotMillis < beforeMillis) {
                    app.alarmScheduler.cancelAllPendingForDose(medId, notif.dateIso, notif.timeString)
                    NotificationHelper.cancelDoseNotification(context, medId, notif.dateIso, notif.timeString)
                    app.medicationRepository.markMissedIfUnhandled(medId, notif.dateIso, notif.timeString)
                }
            }

            // 2. Also check the immediately preceding scheduled occurrence in Room (even if its notification was cleared)
            val previous = app.alarmScheduler.computePreviousOccurrence(
                medication = item.medication,
                sortedTimes = item.sortedTimes,
                beforeMillis = beforeMillis
            )
            if (previous != null) {
                val (_, prevDate, prevTime) = previous
                if (prevDate != excludeDateIso || prevTime != excludeTime) {
                    app.alarmScheduler.cancelAllPendingForDose(medId, prevDate, prevTime)
                    NotificationHelper.cancelDoseNotification(context, medId, prevDate, prevTime)
                    app.medicationRepository.markMissedIfUnhandled(medId, prevDate, prevTime)
                }
            }
        }

        private fun IntakeStatus?.isFinalized(): Boolean =
            this == IntakeStatus.TAKEN || this == IntakeStatus.SKIPPED || this == IntakeStatus.MISSED
    }
}
