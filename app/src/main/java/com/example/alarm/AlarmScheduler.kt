package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.local.entity.MedicationEntity
import com.example.data.model.AppDate
import com.example.data.model.AppTime
import com.example.data.model.MedicationWithSchedules
import java.util.Calendar

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    /**
     * Schedules the very next upcoming alarm for [item] using [AlarmManager.setAlarmClock].
     * Automatically stops scheduling if the treatment is inactive or past its endDateIso.
     */
    fun scheduleNext(item: MedicationWithSchedules, nowMillis: Long = System.currentTimeMillis()) {
        cancelForMedication(item.medication.id)
        if (!item.medication.isActive || item.schedules.isEmpty()) return

        val next = computeNextOccurrence(item.medication, item.sortedTimes, nowMillis) ?: return
        val (triggerMillis, dateIso, timeString) = next

        val pendingIntent = buildAlarmPendingIntent(
            medicationId = item.medication.id,
            dateIso = dateIso,
            timeString = timeString,
            requestCode = requestCodeForMedication(item.medication.id),
            action = AlarmReceiver.ACTION_FIRE_DOSE,
            nudgeCount = 0
        )
        scheduleAlarmClockSafely(triggerMillis, pendingIntent)
    }

    /**
     * Schedules a 5-minute follow-up nudge alarm for an unconfirmed dose.
     * Replaces any existing pending nudge for the same medication/date/time.
     */
    fun scheduleNudge(
        medicationId: Long,
        dateIso: String,
        timeString: String,
        nudgeCount: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val triggerMillis = nowMillis + NUDGE_INTERVAL_MINUTES * 60_000L
        val pendingIntent = buildAlarmPendingIntent(
            medicationId = medicationId,
            dateIso = dateIso,
            timeString = timeString,
            requestCode = requestCodeForNudge(medicationId, dateIso, timeString),
            action = AlarmReceiver.ACTION_FIRE_NUDGE,
            nudgeCount = nudgeCount.coerceAtLeast(1)
        )
        scheduleAlarmClockSafely(triggerMillis, pendingIntent)
    }

    /**
     * Schedules a one-shot snooze reminder [snoozeMinutes] from now using [AlarmManager.setAlarmClock].
     */
    fun scheduleSnooze(
        medicationId: Long,
        dateIso: String,
        timeString: String,
        snoozeMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        // Avoid double-ringing while snoozed
        cancelNudge(medicationId, dateIso, timeString)
        val triggerMillis = nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
        val pendingIntent = buildAlarmPendingIntent(
            medicationId = medicationId,
            dateIso = dateIso,
            timeString = timeString,
            requestCode = requestCodeForSnooze(medicationId, timeString),
            action = AlarmReceiver.ACTION_FIRE_SNOOZE,
            nudgeCount = 1
        )
        scheduleAlarmClockSafely(triggerMillis, pendingIntent)
    }

    fun cancelForMedication(medicationId: Long) {
        cancelBroadcast(requestCodeForMedication(medicationId), AlarmReceiver.ACTION_FIRE_DOSE)
    }

    fun cancelNudge(medicationId: Long, dateIso: String, timeString: String) {
        cancelBroadcast(
            requestCodeForNudge(medicationId, dateIso, timeString),
            AlarmReceiver.ACTION_FIRE_NUDGE
        )
    }

    fun cancelSnooze(medicationId: Long, timeString: String) {
        cancelBroadcast(
            requestCodeForSnooze(medicationId, timeString),
            AlarmReceiver.ACTION_FIRE_SNOOZE
        )
    }

    /**
     * Cancels all pending follow-up nudges and snoozes for a specific dose occurrence.
     */
    fun cancelAllPendingForDose(medicationId: Long, dateIso: String, timeString: String) {
        cancelNudge(medicationId, dateIso, timeString)
        cancelSnooze(medicationId, timeString)
    }

    fun rescheduleAll(
        medications: List<MedicationWithSchedules>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        medications.forEach { item ->
            if (item.medication.isActive) {
                scheduleNext(item, nowMillis)
            } else {
                cancelForMedication(item.medication.id)
            }
        }
    }

    /**
     * Computes exact epoch millis for a given [dateIso] and [timeString] (HH:mm) in local time.
     */
    fun computeOccurrenceMillis(dateIso: String, timeString: String): Long {
        val date = AppDate.fromIso(dateIso)
        val time = AppTime.fromString(timeString)
        return date.toCalendar(time.hour, time.minute, 0).timeInMillis
    }

    /**
     * Finds the earliest scheduled occurrence strictly after [nowMillis], respecting startDateIso,
     * frequency rules, and endDateIso (auto-stop at end of treatment).
     */
    fun computeNextOccurrence(
        medication: MedicationEntity,
        sortedTimes: List<AppTime>,
        nowMillis: Long = System.currentTimeMillis()
    ): Triple<Long, String, String>? {
        if (sortedTimes.isEmpty()) return null
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val today = AppDate.fromCalendar(calNow)
        val start = AppDate.fromIso(medication.startDateIso)
        val end = medication.effectiveEndDate()

        val searchStart = if (start > today) start else today
        if (end != null && searchStart > end) return null

        // Look ahead up to 400 days (covers yearly intervals & leap years)
        val maxLookAheadDays = 400
        for (offset in 0..maxLookAheadDays) {
            val candidateDate = searchStart.addDays(offset)
            if (end != null && candidateDate > end) return null
            if (!medication.isScheduledOn(candidateDate)) continue

            for (time in sortedTimes) {
                val triggerMillis = candidateDate.toCalendar(time.hour, time.minute, 0).timeInMillis
                if (triggerMillis > nowMillis + 1_500L) {
                    return Triple(triggerMillis, candidateDate.toIso(), time.format())
                }
            }
        }
        return null
    }

    /**
     * Finds the most recent scheduled occurrence strictly before [beforeMillis] (up to [maxLookBackDays] days back).
     * Used to close prior unhandled doses as MISSED when a new dose arrives, or to resume active nudges after reboot.
     */
    fun computePreviousOccurrence(
        medication: MedicationEntity,
        sortedTimes: List<AppTime>,
        beforeMillis: Long,
        maxLookBackDays: Int = 14
    ): Triple<Long, String, String>? {
        if (sortedTimes.isEmpty()) return null
        val calRef = Calendar.getInstance().apply { timeInMillis = beforeMillis }
        val refDate = AppDate.fromCalendar(calRef)
        val start = AppDate.fromIso(medication.startDateIso)
        val end = medication.effectiveEndDate()
        val descendingTimes = sortedTimes.asReversed()

        for (offset in 0..maxLookBackDays) {
            val candidateDate = refDate.addDays(-offset)
            if (candidateDate < start) return null
            if (end != null && candidateDate > end) continue
            if (!medication.isScheduledOn(candidateDate)) continue

            for (time in descendingTimes) {
                val triggerMillis = candidateDate.toCalendar(time.hour, time.minute, 0).timeInMillis
                if (triggerMillis < beforeMillis - 1_000L) {
                    return Triple(triggerMillis, candidateDate.toIso(), time.format())
                }
            }
        }
        return null
    }

    private fun scheduleAlarmClockSafely(triggerMillis: Long, pendingIntent: PendingIntent) {
        val manager = alarmManager ?: return
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }

        try {
            if (canExact) {
                val showAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val showPendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    showAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val clockInfo = AlarmManager.AlarmClockInfo(triggerMillis, showPendingIntent)
                manager.setAlarmClock(clockInfo, pendingIntent)
            } else {
                // Graceful fallback when exact alarm permission is revoked by user
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
            }
        } catch (_: Exception) {
            runCatching {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
            }
        }
    }

    private fun cancelBroadcast(requestCode: Int, action: String) {
        val manager = alarmManager ?: return
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            manager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildAlarmPendingIntent(
        medicationId: Long,
        dateIso: String,
        timeString: String,
        requestCode: Int,
        action: String,
        nudgeCount: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationHelper.EXTRA_MED_ID, medicationId)
            putExtra(NotificationHelper.EXTRA_DATE_ISO, dateIso)
            putExtra(NotificationHelper.EXTRA_TIME, timeString)
            putExtra(NotificationHelper.EXTRA_NUDGE_COUNT, nudgeCount)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun requestCodeForMedication(medicationId: Long): Int =
        (medicationId.hashCode() and 0x0FFFFFFF)

    internal fun requestCodeForSnooze(medicationId: Long, timeString: String): Int =
        0x20000000 or (("${medicationId}_$timeString").hashCode() and 0x0FFFFFFF)

    internal fun requestCodeForNudge(medicationId: Long, dateIso: String, timeString: String): Int =
        0x40000000 or (("${medicationId}_${dateIso}_$timeString").hashCode() and 0x0FFFFFFF)

    companion object {
        const val NUDGE_INTERVAL_MINUTES = 5
        /** Safety upper bound when no future occurrence exists (24 hours at 5-min intervals). */
        const val MAX_NUDGE_COUNT = 288
        const val REBOOT_NUDGE_WINDOW_MILLIS = 24L * 60L * 60L * 1000L
    }
}
