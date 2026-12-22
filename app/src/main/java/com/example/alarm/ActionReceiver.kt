package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.MedReminderApp
import com.example.data.model.IntakeStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)
        if (action == ACTION_DISMISS_TEST) {
            if (notifId >= 0) NotificationHelper.cancelNotification(context, notifId)
            return
        }

        val medId = intent.getLongExtra(NotificationHelper.EXTRA_MED_ID, -1L)
        val dateIso = intent.getStringExtra(NotificationHelper.EXTRA_DATE_ISO) ?: return
        val timeString = intent.getStringExtra(NotificationHelper.EXTRA_TIME) ?: return
        if (medId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as MedReminderApp
                processAction(
                    context = context,
                    app = app,
                    action = action,
                    medId = medId,
                    dateIso = dateIso,
                    timeString = timeString
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TAKEN = "com.example.sauge.ACTION_TAKEN"
        const val ACTION_SNOOZE = "com.example.sauge.ACTION_SNOOZE"
        const val ACTION_SKIP = "com.example.sauge.ACTION_SKIP"
        const val ACTION_DISMISS_TEST = "com.example.sauge.ACTION_DISMISS_TEST"

        suspend fun processAction(
            context: Context,
            app: MedReminderApp,
            action: String,
            medId: Long,
            dateIso: String,
            timeString: String
        ) {
            when (action) {
                ACTION_TAKEN -> {
                    app.alarmScheduler.cancelAllPendingForDose(medId, dateIso, timeString)
                    NotificationHelper.cancelDoseNotification(context, medId, dateIso, timeString)
                    app.medicationRepository.recordIntake(medId, dateIso, timeString, IntakeStatus.TAKEN)
                    pushLogToCloudBestEffort(app, medId, dateIso, timeString, IntakeStatus.TAKEN)
                }
                ACTION_SKIP -> {
                    app.alarmScheduler.cancelAllPendingForDose(medId, dateIso, timeString)
                    NotificationHelper.cancelDoseNotification(context, medId, dateIso, timeString)
                    app.medicationRepository.recordIntake(medId, dateIso, timeString, IntakeStatus.SKIPPED)
                    pushLogToCloudBestEffort(app, medId, dateIso, timeString, IntakeStatus.SKIPPED)
                }
                ACTION_SNOOZE -> {
                    app.alarmScheduler.cancelNudge(medId, dateIso, timeString)
                    NotificationHelper.cancelDoseNotification(context, medId, dateIso, timeString)
                    val settings = app.settingsRepository.getSettingsOnce()
                    app.alarmScheduler.scheduleSnooze(
                        medicationId = medId,
                        dateIso = dateIso,
                        timeString = timeString,
                        snoozeMinutes = settings.snoozeMinutes
                    )
                }
            }
        }

        private suspend fun pushLogToCloudBestEffort(
            app: MedReminderApp,
            medId: Long,
            dateIso: String,
            timeString: String,
            status: IntakeStatus
        ) {
            runCatching {
                val repo = app.cloudSyncRepository
                if (repo.currentUserIdOrNull() == null) return
                val syncId = app.medicationRepository.getMedicationById(medId)?.medication?.syncId
                    ?.takeIf { it.isNotBlank() } ?: return
                repo.pushIntakeLog(syncId, dateIso, timeString, status, System.currentTimeMillis())
            }
        }
    }
}
