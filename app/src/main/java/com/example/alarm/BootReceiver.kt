package com.example.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import com.example.MedReminderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val relevant = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
        if (action !in relevant) return

        // Credential-encrypted Room DB is only readable once the user unlocks the device
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
            if (userManager != null && !userManager.isUserUnlocked) return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as MedReminderApp
                rescheduleAfterSystemEvent(context, app, System.currentTimeMillis())
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        suspend fun rescheduleAfterSystemEvent(
            context: Context,
            app: MedReminderApp,
            nowMillis: Long
        ) {
            NotificationHelper.createChannels(context)
            val active = app.medicationRepository.getActiveMedicationsOnce()
            app.alarmScheduler.rescheduleAll(active, nowMillis)

            // Re-arm active 5-minute nudge only for the most recent unhandled dose (within 24h),
            // and mark older unhandled doses as MISSED in Room.
            active.forEach { item ->
                val medId = item.medication.id
                val prev = app.alarmScheduler.computePreviousOccurrence(
                    medication = item.medication,
                    sortedTimes = item.sortedTimes,
                    beforeMillis = nowMillis
                ) ?: return@forEach

                val (prevMillis, prevDate, prevTime) = prev

                // Close any occurrence strictly earlier than the most recent past one
                AlarmReceiver.closePreviousUnhandledDoses(
                    context = context,
                    app = app,
                    item = item,
                    beforeMillis = prevMillis,
                    excludeDateIso = prevDate,
                    excludeTime = prevTime
                )

                val existingStatus = app.medicationRepository.getIntakeStatus(medId, prevDate, prevTime)
                if (existingStatus != null) return@forEach

                val ageMillis = nowMillis - prevMillis
                if (ageMillis in 0L..AlarmScheduler.REBOOT_NUDGE_WINDOW_MILLIS) {
                    app.alarmScheduler.scheduleNudge(
                        medicationId = medId,
                        dateIso = prevDate,
                        timeString = prevTime,
                        nudgeCount = 1,
                        nowMillis = nowMillis
                    )
                } else {
                    app.alarmScheduler.cancelAllPendingForDose(medId, prevDate, prevTime)
                    NotificationHelper.cancelDoseNotification(context, medId, prevDate, prevTime)
                    app.medicationRepository.markMissedIfUnhandled(medId, prevDate, prevTime)
                }
            }
        }
    }
}
