package com.example.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.MedReminderApp
import com.example.data.local.entity.MedicationEntity
import com.example.data.model.AppDate
import com.example.data.model.AppSettings
import com.example.data.model.AppTime
import com.example.data.model.DurationType
import com.example.data.model.FrequencyType
import com.example.data.model.IntakeStatus
import com.example.data.model.MealInstruction
import com.example.data.model.MedicationForm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationSystemTest {

    private lateinit var app: MedReminderApp
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<MedReminderApp>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        NotificationHelper.createChannels(app)
        notificationManager.cancelAll()
    }

    private suspend fun insertMed(
        name: String,
        dosage: String = "500 mg",
        quantity: String = "1",
        times: List<AppTime>,
        startDateIso: String = AppDate.today().toIso()
    ): Long {
        val entity = MedicationEntity(
            name = name,
            dosage = dosage,
            form = MedicationForm.TABLET,
            quantity = quantity,
            frequencyType = FrequencyType.DAILY,
            startDateIso = startDateIso,
            durationType = DurationType.CONTINUOUS,
            mealInstruction = MealInstruction.AFTER_MEAL,
            isActive = true
        )
        return app.medicationRepository.saveMedication(entity, times)
    }

    @Test
    fun reminder_messages_rotate_and_never_suggest_doubling() {
        val med = MedicationEntity(
            id = 1L,
            name = "Fer",
            dosage = "80 mg",
            form = MedicationForm.TABLET,
            quantity = "1",
            frequencyType = FrequencyType.DAILY,
            startDateIso = "2026-12-22",
            durationType = DurationType.CONTINUOUS
        )

        val m0 = NotificationHelper.buildReminderMessage(med, 0)
        val m1 = NotificationHelper.buildReminderMessage(med, 1)
        val m2 = NotificationHelper.buildReminderMessage(med, 2)
        val m3 = NotificationHelper.buildReminderMessage(med, 3)

        assertEquals("C'est l'heure de prendre Fer, 1 comprimé, 80 mg", m0)
        assertEquals("Vous n'avez pas encore pris Fer", m1)
        assertEquals("Rappel : Fer vous attend", m2)
        assertEquals("Vous n'avez pas encore pris Fer", m3)

        listOf(m0, m1, m2, m3).forEach { msg ->
            assertTrue(!msg.lowercase().contains("doubl"))
            assertTrue(!msg.lowercase().contains("rattrap"))
        }
    }

    @Test
    fun alarm_uses_setAlarmClock_and_chains_5_minute_nudges_until_taken() = runBlocking {
        val todayIso = AppDate.today().toIso()
        val medId = insertMed(name = "Magnésium", dosage = "300 mg", times = listOf(AppTime(8, 0), AppTime(20, 0)))
        val doseMillis = app.alarmScheduler.computeOccurrenceMillis(todayIso, "08:00")

        // 1. Initial dose fires
        AlarmReceiver.processAlarm(
            context = app,
            app = app,
            action = AlarmReceiver.ACTION_FIRE_DOSE,
            medId = medId,
            dateIso = todayIso,
            timeString = "08:00",
            nudgeCount = 0,
            nowMillis = doseMillis
        )

        val notifId = NotificationHelper.notificationIdFor(medId, todayIso, "08:00")
        val initialNotif = notificationManager.activeNotifications.firstOrNull { it.id == notifId }?.notification
        assertNotNull(initialNotif)
        assertEquals(
            "C'est l'heure de prendre Magnésium, 1 comprimé, 300 mg",
            initialNotif?.extras?.getString(Notification.EXTRA_TEXT)
        )
        assertEquals(2, initialNotif?.actions?.size)
        assertEquals("J'ai pris", initialNotif?.actions?.get(0)?.title.toString())
        assertEquals("Je ne le prends pas", initialNotif?.actions?.get(1)?.title.toString())

        // Verify next dose AND 5-min nudge were both scheduled via setAlarmClock()
        val scheduled = shadowOf(alarmManager).scheduledAlarms
        assertTrue(scheduled.any { it.alarmClockInfo != null })
        val nudgeAlarm = scheduled.firstOrNull {
            shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_FIRE_NUDGE
        }
        assertNotNull(nudgeAlarm)
        assertEquals(doseMillis + 5 * 60_000L, nudgeAlarm!!.triggerAtTime)

        // 2. First 5-minute nudge fires -> updates SAME notification ID with new message
        AlarmReceiver.processAlarm(
            context = app,
            app = app,
            action = AlarmReceiver.ACTION_FIRE_NUDGE,
            medId = medId,
            dateIso = todayIso,
            timeString = "08:00",
            nudgeCount = 1,
            nowMillis = doseMillis + 5 * 60_000L
        )
        val updatedNotif = notificationManager.activeNotifications.firstOrNull { it.id == notifId }?.notification
        assertNotNull(updatedNotif)
        assertEquals(
            "Vous n'avez pas encore pris Magnésium",
            updatedNotif?.extras?.getString(Notification.EXTRA_TEXT)
        )

        // 3. Second 5-minute nudge fires -> rotates message again
        AlarmReceiver.processAlarm(
            context = app,
            app = app,
            action = AlarmReceiver.ACTION_FIRE_NUDGE,
            medId = medId,
            dateIso = todayIso,
            timeString = "08:00",
            nudgeCount = 2,
            nowMillis = doseMillis + 10 * 60_000L
        )
        val secondNudgeNotif = notificationManager.activeNotifications.firstOrNull { it.id == notifId }?.notification
        assertEquals(
            "Rappel : Magnésium vous attend",
            secondNudgeNotif?.extras?.getString(Notification.EXTRA_TEXT)
        )

        // 4. User taps "J'ai pris" -> cancels nudge, removes notification, saves TAKEN in Room
        ActionReceiver.processAction(
            context = app,
            app = app,
            action = ActionReceiver.ACTION_TAKEN,
            medId = medId,
            dateIso = todayIso,
            timeString = "08:00"
        )
        assertNull(notificationManager.activeNotifications.firstOrNull { it.id == notifId })
        assertEquals(IntakeStatus.TAKEN, app.medicationRepository.getIntakeStatus(medId, todayIso, "08:00"))
        val remainingNudges = shadowOf(alarmManager).scheduledAlarms.filter {
            shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_FIRE_NUDGE
        }
        assertTrue(remainingNudges.isEmpty())
    }

    @Test
    fun same_time_medications_are_grouped_and_individually_dismissed() = runBlocking {
        val todayIso = AppDate.today().toIso()
        val time = "14:00"
        val med1Id = insertMed(name = "Fer", dosage = "80 mg", times = listOf(AppTime(14, 0)))
        val med2Id = insertMed(name = "Vitamine C", dosage = "500 mg", times = listOf(AppTime(14, 0)))
        val med1 = app.medicationRepository.getMedicationById(med1Id)!!.medication
        val med2 = app.medicationRepository.getMedicationById(med2Id)!!.medication
        val settings = AppSettings(soundEnabled = true, vibrationEnabled = true)

        NotificationHelper.showDoseNotification(app, med1, todayIso, time, settings, nudgeCount = 0)
        NotificationHelper.showDoseNotification(app, med2, todayIso, time, settings, nudgeCount = 0)

        val summaryId = NotificationHelper.groupSummaryNotificationId(todayIso, time)
        val groupKey = NotificationHelper.groupKeyFor(todayIso, time)
        val summary = notificationManager.activeNotifications.firstOrNull { it.id == summaryId }?.notification
        assertNotNull(summary)
        assertEquals(groupKey, summary?.group)
        assertTrue((summary!!.flags and Notification.FLAG_GROUP_SUMMARY) != 0)
        assertEquals("2 médicaments à prendre · 14:00", summary.extras.getString(Notification.EXTRA_TITLE))

        // Mark first medication taken -> summary disappears while second remains visible
        ActionReceiver.processAction(app, app, ActionReceiver.ACTION_TAKEN, med1Id, todayIso, time)
        assertNull(notificationManager.activeNotifications.firstOrNull { it.id == summaryId })
        val med2NotifId = NotificationHelper.notificationIdFor(med2Id, todayIso, time)
        assertNotNull(notificationManager.activeNotifications.firstOrNull { it.id == med2NotifId })
        assertEquals(IntakeStatus.TAKEN, app.medicationRepository.getIntakeStatus(med1Id, todayIso, time))
        assertNull(app.medicationRepository.getIntakeStatus(med2Id, todayIso, time))
    }

    @Test
    fun next_dose_stops_old_nudges_and_marks_previous_dose_missed_in_room() = runBlocking {
        val todayIso = AppDate.today().toIso()
        val medId = insertMed(name = "Antibiotique", dosage = "1 g", times = listOf(AppTime(8, 0), AppTime(20, 0)))
        val morningMillis = app.alarmScheduler.computeOccurrenceMillis(todayIso, "08:00")
        val eveningMillis = app.alarmScheduler.computeOccurrenceMillis(todayIso, "20:00")

        // Morning fires and schedules nudge
        AlarmReceiver.processAlarm(app, app, AlarmReceiver.ACTION_FIRE_DOSE, medId, todayIso, "08:00", 0, morningMillis)
        val morningNotifId = NotificationHelper.notificationIdFor(medId, todayIso, "08:00")
        assertNotNull(notificationManager.activeNotifications.firstOrNull { it.id == morningNotifId })

        // Evening dose arrives -> morning notification cleared, nudge cancelled, Room status = MISSED
        AlarmReceiver.processAlarm(app, app, AlarmReceiver.ACTION_FIRE_DOSE, medId, todayIso, "20:00", 0, eveningMillis)
        assertNull(notificationManager.activeNotifications.firstOrNull { it.id == morningNotifId })
        assertEquals(IntakeStatus.MISSED, app.medicationRepository.getIntakeStatus(medId, todayIso, "08:00"))
        val eveningNotifId = NotificationHelper.notificationIdFor(medId, todayIso, "20:00")
        assertNotNull(notificationManager.activeNotifications.firstOrNull { it.id == eveningNotifId })
    }

    @Test
    fun skip_stops_nudges_and_records_skipped_in_room() = runBlocking {
        val todayIso = AppDate.today().toIso()
        val medId = insertMed(name = "Doliprane", dosage = "500 mg", times = listOf(AppTime(12, 0)))
        val noonMillis = app.alarmScheduler.computeOccurrenceMillis(todayIso, "12:00")

        AlarmReceiver.processAlarm(app, app, AlarmReceiver.ACTION_FIRE_DOSE, medId, todayIso, "12:00", 0, noonMillis)
        ActionReceiver.processAction(app, app, ActionReceiver.ACTION_SKIP, medId, todayIso, "12:00")

        val notifId = NotificationHelper.notificationIdFor(medId, todayIso, "12:00")
        assertNull(notificationManager.activeNotifications.firstOrNull { it.id == notifId })
        assertEquals(IntakeStatus.SKIPPED, app.medicationRepository.getIntakeStatus(medId, todayIso, "12:00"))
    }

    @Test
    fun reboot_reschedules_next_dose_and_resumes_recent_unhandled_nudge() = runBlocking {
        val todayIso = AppDate.today().toIso()
        val medId = insertMed(name = "Vitamine D", dosage = "1000 UI", times = listOf(AppTime(8, 0), AppTime(20, 0)))
        val morningMillis = app.alarmScheduler.computeOccurrenceMillis(todayIso, "08:00")
        val afterRebootMillis = morningMillis + 15 * 60_000L

        shadowOf(alarmManager).scheduledAlarms.clear()
        BootReceiver.rescheduleAfterSystemEvent(app, app, afterRebootMillis)

        val scheduled = shadowOf(alarmManager).scheduledAlarms
        assertTrue(
            "Expected next dose alarm to be rescheduled",
            scheduled.any { shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_FIRE_DOSE }
        )
        assertTrue(
            "Expected active 5-min nudge for recent unhandled morning dose",
            scheduled.any {
                val i: Intent = shadowOf(it.operation).savedIntent
                i.action == AlarmReceiver.ACTION_FIRE_NUDGE &&
                    i.getLongExtra(NotificationHelper.EXTRA_MED_ID, -1L) == medId &&
                    i.getStringExtra(NotificationHelper.EXTRA_TIME) == "08:00"
            }
        )
    }
}
