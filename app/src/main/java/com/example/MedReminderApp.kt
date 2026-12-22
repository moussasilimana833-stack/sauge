package com.example

import android.app.Application
import android.util.Log
import com.example.alarm.AlarmScheduler
import com.example.alarm.NotificationHelper
import com.example.data.cloud.CloudSyncRepository
import com.example.data.local.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MedicationRepository
import com.example.util.StartupCrashLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MedReminderApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set
    lateinit var medicationRepository: MedicationRepository
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var alarmScheduler: AlarmScheduler
        private set
    val cloudSyncRepository: CloudSyncRepository by lazy {
        CloudSyncRepository(this)
    }

    override fun onCreate() {
        super.onCreate()
        StartupCrashLog.install(this)

        database = AppDatabase.getInstance(this)
        medicationRepository = MedicationRepository(
            medicationDao = database.medicationDao(),
            intakeLogDao = database.intakeLogDao()
        )
        settingsRepository = SettingsRepository(this)
        alarmScheduler = AlarmScheduler(this)

        runCatching {
            NotificationHelper.createChannels(this)
        }.onFailure { error ->
            Log.e("SaugeStartup", "Failed to create notification channels", error)
        }

        // Ensure alarms are consistent on every cold start without ever crashing the app
        appScope.launch {
            runCatching {
                val active = medicationRepository.getActiveMedicationsOnce()
                alarmScheduler.rescheduleAll(active)
            }.onFailure { error ->
                Log.e("SaugeStartup", "Failed to reschedule alarms on cold start", error)
            }
        }
    }
}
