package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.credentials.CredentialManager
import com.example.MedReminderApp
import com.example.alarm.NotificationHelper
import com.example.alarm.ReminderReliability
import com.example.auth.performSignOut
import com.example.data.cloud.UserProfileCloud
import com.example.data.cloud.friendlyFirebaseErrorFr
import com.example.data.cloud.isOfflineFirestoreError
import com.example.data.local.entity.MedicationEntity
import com.example.data.model.AppDate
import com.example.data.model.AppSettings
import com.example.data.model.AppTime
import com.example.data.model.DayAdherenceSummary
import com.example.data.model.DurationType
import com.example.data.model.FrequencyType
import com.example.data.model.IntakeStatus
import com.example.data.model.MealInstruction
import com.example.data.model.MedicationForm
import com.example.data.model.MedicationWithSchedules
import com.example.data.model.ReliabilityStatus
import com.example.data.model.ScheduledDoseUi
import com.example.data.model.ThemeMode
import com.example.data.model.formatTimeMillisFr
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt

enum class SyncStatus(val labelFr: String) {
    IDLE("Sauvegarde prête"),
    SYNCING("Synchronisation…"),
    SYNCED("Sauvegardé dans le cloud"),
    OFFLINE("Hors ligne — synchronisation en attente"),
    ERROR("Synchronisation en attente")
}

enum class AppTab {
    TODAY,
    MEDICATIONS,
    HISTORY,
    SETTINGS
}

data class MonthAdherenceSummary(
    val year: Int,
    val month: Int,
    val takenCount: Int,
    val skippedCount: Int,
    val missedCount: Int
) {
    val evaluatedCount: Int get() = takenCount + skippedCount + missedCount
    val percentage: Int?
        get() = if (evaluatedCount == 0) null
        else ((takenCount.toFloat() / evaluatedCount.toFloat()) * 100f).roundToInt()
}

data class UndoDoseEvent(
    val message: String,
    val dose: ScheduledDoseUi,
    val previousStatus: IntakeStatus
)

data class PendingSkipConfirmation(
    val medicationId: Long,
    val medicationName: String,
    val doseLabel: String,
    val dateIso: String,
    val timeString: String,
    val sourceDose: ScheduledDoseUi? = null
)

data class MedicationDraft(
    val id: Long = 0L,
    val name: String = "",
    val dosage: String = "",
    val form: MedicationForm = MedicationForm.TABLET,
    val quantity: String = "1",
    val frequencyType: FrequencyType = FrequencyType.DAILY,
    val selectedDays: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
    val intervalDays: Int = 2,
    val times: List<AppTime> = listOf(AppTime(8, 0)),
    val startDate: AppDate = AppDate.today(),
    val durationType: DurationType = DurationType.CONTINUOUS,
    val durationDays: Int = 7,
    val endDate: AppDate = AppDate.today().addDays(6),
    val mealInstruction: MealInstruction = MealInstruction.NONE,
    val isActive: Boolean = true,
    val photoPath: String? = null,
    val syncId: String = ""
) {
    fun computeEndDateIso(): String? {
        return when (durationType) {
            DurationType.CONTINUOUS -> null
            DurationType.DAYS_COUNT -> startDate.addDays((durationDays - 1).coerceAtLeast(0)).toIso()
            DurationType.END_DATE -> if (endDate < startDate) startDate.toIso() else endDate.toIso()
        }
    }

    fun isStepValid(step: Int): Boolean {
        return when (step) {
            0 -> name.isNotBlank() && quantity.trim().isNotEmpty()
            1 -> when (frequencyType) {
                FrequencyType.DAILY -> true
                FrequencyType.WEEKLY_DAYS -> selectedDays.isNotEmpty()
                FrequencyType.INTERVAL_DAYS -> intervalDays >= 1
            }
            2 -> times.isNotEmpty()
            else -> true
        }
    }

    companion object {
        fun fromEntity(item: MedicationWithSchedules): MedicationDraft {
            val med = item.medication
            val start = AppDate.fromIso(med.startDateIso)
            val end = med.effectiveEndDate() ?: start.addDays(6)
            return MedicationDraft(
                id = med.id,
                name = med.name,
                dosage = med.dosage,
                form = med.form,
                quantity = med.quantity,
                frequencyType = med.frequencyType,
                selectedDays = med.parsedDaysOfWeek().ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) },
                intervalDays = med.intervalDays.coerceAtLeast(1),
                times = item.sortedTimes.ifEmpty { listOf(AppTime(8, 0)) },
                startDate = start,
                durationType = med.durationType,
                durationDays = med.durationDays ?: 7,
                endDate = end,
                mealInstruction = med.mealInstruction,
                isActive = med.isActive,
                photoPath = med.photoPath,
                syncId = med.syncId
            )
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MedReminderApp
    private val medRepo = app.medicationRepository
    private val settingsRepo = app.settingsRepository
    private val alarmScheduler = app.alarmScheduler
    private val cloudSyncRepo by lazy { app.cloudSyncRepository }

    private var profileObserverJob: Job? = null
    private var activeCloudUid: String? = null

    private val _userProfile = MutableStateFlow<UserProfileCloud?>(null)
    val userProfile: StateFlow<UserProfileCloud?> = _userProfile.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus.IDLE)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _isAccountBusy = MutableStateFlow(false)
    val isAccountBusy: StateFlow<Boolean> = _isAccountBusy.asStateFlow()

    private val _selectedTab = MutableStateFlow(AppTab.TODAY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _todayDate = MutableStateFlow(AppDate.today())
    val todayDate: StateFlow<AppDate> = _todayDate.asStateFlow()

    private val _historyMonth = MutableStateFlow(AppDate.today().firstOfMonth())
    val historyMonth: StateFlow<AppDate> = _historyMonth.asStateFlow()

    private val _historySelectedDate = MutableStateFlow(AppDate.today())
    val historySelectedDate: StateFlow<AppDate> = _historySelectedDate.asStateFlow()

    private val _reliability = MutableStateFlow(ReminderReliability.checkStatus(application))
    val reliability: StateFlow<ReliabilityStatus> = _reliability.asStateFlow()

    val settingsLoaded: StateFlow<Boolean> = settingsRepo.settingsFlow
        .map { true }
        .catch { emit(true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .catch { emit(AppSettings()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val allMedications: StateFlow<List<MedicationWithSchedules>> = medRepo.allMedications
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayDoses: StateFlow<List<ScheduledDoseUi>> = _todayDate
        .flatMapLatest { medRepo.observeDosesForDate(it) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Read-only last 7 days doses (today inclusive) for the 4th swipeable Home page */
    val last7DaysDoses: StateFlow<List<ScheduledDoseUi>> = _todayDate
        .flatMapLatest { today ->
            val flows = (0..6).map { offset -> medRepo.observeDosesForDate(today.addDays(-offset)) }
            combine(flows) { arrays -> arrays.flatMap { it } }
        }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Read-only current calendar week doses (Monday..Sunday) for the Historique Semaine view */
    val currentWeekDoses: StateFlow<List<ScheduledDoseUi>> = _todayDate
        .flatMapLatest { today ->
            val monday = today.addDays(-(today.dayOfWeekIso() - 1))
            val flows = (0..6).map { offset -> medRepo.observeDosesForDate(monday.addDays(offset)) }
            combine(flows) { arrays -> arrays.flatMap { it } }
        }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monthAdherence: StateFlow<Map<String, DayAdherenceSummary>> = _historyMonth
        .flatMapLatest { medRepo.observeMonthAdherence(it) }
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Read-only 12-month adherence summary for the Historique Année view */
    val yearMonthSummaries: StateFlow<List<MonthAdherenceSummary>> = _historyMonth
        .map { it.year }
        .distinctUntilChanged()
        .flatMapLatest { year ->
            val flows = (1..12).map { month ->
                medRepo.observeMonthAdherence(AppDate(year, month, 1)).map { map ->
                    val values = map.values
                    MonthAdherenceSummary(
                        year = year,
                        month = month,
                        takenCount = values.sumOf { it.takenCount },
                        skippedCount = values.sumOf { it.skippedCount },
                        missedCount = values.sumOf { it.missedCount }
                    )
                }
            }
            combine(flows) { it.toList() }
        }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedDayDoses: StateFlow<List<ScheduledDoseUi>> = _historySelectedDate
        .flatMapLatest { medRepo.observeDosesForDate(it) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Next planned medication occurrence (across future days) for the "Tout est à jour" hero state */
    val nextUpcomingDoseLabel: StateFlow<String?> = combine(allMedications, _todayDate) { meds, today ->
        val now = System.currentTimeMillis()
        meds
            .filter { it.medication.isActive && it.schedules.isNotEmpty() }
            .mapNotNull { item ->
                alarmScheduler.computeNextOccurrence(item.medication, item.sortedTimes, now)
                    ?.let { occurrence -> occurrence to item.medication.name }
            }
            .minByOrNull { it.first.first }
            ?.let { (occurrence, medName) ->
                val date = AppDate.fromIso(occurrence.second)
                val time = AppTime.fromString(occurrence.third).formatFr()
                val diff = today.daysUntil(date)
                val dayPart = when (diff) {
                    0L -> "aujourd'hui à $time"
                    1L -> "demain à $time"
                    else -> "${date.formatShortFr()} à $time"
                }
                "$dayPart · $medName"
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _undoEvent = MutableStateFlow<UndoDoseEvent?>(null)
    val undoEvent: StateFlow<UndoDoseEvent?> = _undoEvent.asStateFlow()

    private val _pendingSkipConfirmation = MutableStateFlow<PendingSkipConfirmation?>(null)
    val pendingSkipConfirmation: StateFlow<PendingSkipConfirmation?> = _pendingSkipConfirmation.asStateFlow()

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun refreshDateAndReliability() {
        _todayDate.value = AppDate.today()
        _reliability.value = ReminderReliability.checkStatus(app)
        viewModelScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val active = medRepo.getActiveMedicationsOnce()
                active.forEach { item ->
                    val next = alarmScheduler.computeNextOccurrence(item.medication, item.sortedTimes, now)
                    // Close any scheduled dose older than the most recent occurrence
                    val prev = alarmScheduler.computePreviousOccurrence(item.medication, item.sortedTimes, now)
                    if (prev != null) {
                        com.example.alarm.AlarmReceiver.closePreviousUnhandledDoses(
                            context = app,
                            app = app,
                            item = item,
                            beforeMillis = prev.first,
                            excludeDateIso = prev.second,
                            excludeTime = prev.third
                        )
                        // If the most recent occurrence is already superseded (> 24h old), mark MISSED
                        val isOldWithoutNext = next == null && (now - prev.first) > com.example.alarm.AlarmScheduler.REBOOT_NUDGE_WINDOW_MILLIS
                        if (isOldWithoutNext) {
                            alarmScheduler.cancelAllPendingForDose(item.medication.id, prev.second, prev.third)
                            NotificationHelper.cancelDoseNotification(app, item.medication.id, prev.second, prev.third)
                            medRepo.markMissedIfUnhandled(item.medication.id, prev.second, prev.third)
                        }
                    }
                }
            }
        }
    }

    fun requestSkipConfirmation(dose: ScheduledDoseUi) {
        _pendingSkipConfirmation.value = PendingSkipConfirmation(
            medicationId = dose.medication.id,
            medicationName = dose.medication.name,
            doseLabel = NotificationHelper.formatDoseAmount(dose.medication),
            dateIso = dose.dateIso,
            timeString = dose.scheduleTime,
            sourceDose = dose
        )
    }

    fun requestSkipConfirmationFromNotification(
        medicationId: Long,
        medicationName: String,
        doseLabel: String,
        dateIso: String,
        timeString: String
    ) {
        _pendingSkipConfirmation.value = PendingSkipConfirmation(
            medicationId = medicationId,
            medicationName = medicationName,
            doseLabel = doseLabel,
            dateIso = dateIso,
            timeString = timeString,
            sourceDose = null
        )
    }

    fun dismissSkipConfirmation() {
        _pendingSkipConfirmation.value = null
    }

    fun confirmSkip() {
        val pending = _pendingSkipConfirmation.value ?: return
        _pendingSkipConfirmation.value = null
        val src = pending.sourceDose
        if (src != null) {
            setDoseStatus(src, IntakeStatus.SKIPPED)
        } else {
            viewModelScope.launch {
                alarmScheduler.cancelAllPendingForDose(pending.medicationId, pending.dateIso, pending.timeString)
                NotificationHelper.cancelDoseNotification(app, pending.medicationId, pending.dateIso, pending.timeString)
                medRepo.recordIntake(
                    medicationId = pending.medicationId,
                    dateIso = pending.dateIso,
                    scheduleTime = pending.timeString,
                    status = IntakeStatus.SKIPPED
                )
                mirrorIntakeLogToCloud(pending.medicationId, pending.dateIso, pending.timeString, IntakeStatus.SKIPPED)
                _feedbackMessage.value = "${pending.medicationName} ignorée — rappels arrêtés"
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearUndoEvent() {
        _undoEvent.value = null
    }

    fun undoLastDoseAction() {
        val pendingUndo = _undoEvent.value ?: return
        _undoEvent.value = null
        viewModelScope.launch {
            val restoreStatus = if (pendingUndo.previousStatus == IntakeStatus.MISSED) {
                IntakeStatus.PENDING
            } else {
                pendingUndo.previousStatus
            }
            medRepo.recordIntake(
                medicationId = pendingUndo.dose.medication.id,
                dateIso = pendingUndo.dose.dateIso,
                scheduleTime = pendingUndo.dose.scheduleTime,
                status = restoreStatus
            )
            mirrorIntakeLogToCloud(
                pendingUndo.dose.medication.id,
                pendingUndo.dose.dateIso,
                pendingUndo.dose.scheduleTime,
                restoreStatus
            )
            val item = medRepo.getMedicationById(pendingUndo.dose.medication.id)
            if (item != null && item.medication.isActive) {
                alarmScheduler.scheduleNext(item)
            }
        }
    }

    fun toggleDoseTaken(dose: ScheduledDoseUi) {
        val nextStatus = if (dose.status == IntakeStatus.TAKEN) IntakeStatus.PENDING else IntakeStatus.TAKEN
        setDoseStatus(dose, nextStatus)
    }

    fun setDoseStatus(dose: ScheduledDoseUi, status: IntakeStatus) {
        val previous = dose.status
        viewModelScope.launch {
            medRepo.recordIntake(
                medicationId = dose.medication.id,
                dateIso = dose.dateIso,
                scheduleTime = dose.scheduleTime,
                status = status
            )
            mirrorIntakeLogToCloud(dose.medication.id, dose.dateIso, dose.scheduleTime, status)
            if (status == IntakeStatus.TAKEN || status == IntakeStatus.SKIPPED || status == IntakeStatus.MISSED) {
                alarmScheduler.cancelAllPendingForDose(dose.medication.id, dose.dateIso, dose.scheduleTime)
            }
            // Dismiss dose notification and update any same-time group summary
            NotificationHelper.cancelDoseNotification(
                app,
                dose.medication.id,
                dose.dateIso,
                dose.scheduleTime
            )
            if (status == IntakeStatus.TAKEN) {
                val nowTime = formatTimeMillisFr(System.currentTimeMillis())
                _undoEvent.value = UndoDoseEvent(
                    message = "Prise enregistrée à $nowTime",
                    dose = dose,
                    previousStatus = previous
                )
            } else if (status == IntakeStatus.SKIPPED) {
                _undoEvent.value = UndoDoseEvent(
                    message = "${dose.medication.name} ignorée",
                    dose = dose,
                    previousStatus = previous
                )
            }
        }
    }

    fun snoozeDose(dose: ScheduledDoseUi) {
        viewModelScope.launch {
            val minutes = settingsRepo.getSettingsOnce().snoozeMinutes
            alarmScheduler.cancelNudge(dose.medication.id, dose.dateIso, dose.scheduleTime)
            alarmScheduler.scheduleSnooze(
                medicationId = dose.medication.id,
                dateIso = dose.dateIso,
                timeString = dose.scheduleTime,
                snoozeMinutes = minutes
            )
            NotificationHelper.cancelDoseNotification(
                app,
                dose.medication.id,
                dose.dateIso,
                dose.scheduleTime
            )
            _feedbackMessage.value = "Rappel reporté de $minutes min"
        }
    }

    fun saveMedication(draft: MedicationDraft, onSaved: ((String?) -> Unit)? = null) {
        viewModelScope.launch {
            val entity = MedicationEntity(
                id = draft.id,
                name = draft.name.trim(),
                dosage = draft.dosage.trim(),
                form = draft.form,
                quantity = draft.quantity.trim().ifEmpty { "1" },
                frequencyType = draft.frequencyType,
                daysOfWeekCsv = if (draft.frequencyType == FrequencyType.WEEKLY_DAYS) {
                    draft.selectedDays.sorted().joinToString(",")
                } else "",
                intervalDays = draft.intervalDays.coerceAtLeast(1),
                startDateIso = draft.startDate.toIso(),
                durationType = draft.durationType,
                durationDays = if (draft.durationType == DurationType.DAYS_COUNT) draft.durationDays.coerceAtLeast(1) else null,
                endDateIso = draft.computeEndDateIso(),
                mealInstruction = draft.mealInstruction,
                isActive = draft.isActive,
                photoPath = draft.photoPath,
                syncId = draft.syncId
            )
            val savedId = medRepo.saveMedication(entity, draft.times)
            val savedItem = medRepo.getMedicationById(savedId)
            var firstReminderLabel: String? = null
            if (savedItem != null) {
                alarmScheduler.scheduleNext(savedItem)
                val occ = alarmScheduler.computeNextOccurrence(savedItem.medication, savedItem.sortedTimes)
                if (occ != null) {
                    val today = AppDate.today()
                    val date = AppDate.fromIso(occ.second)
                    val time = AppTime.fromString(occ.third).formatFr()
                    firstReminderLabel = when (today.daysUntil(date)) {
                        0L -> "aujourd'hui à $time"
                        1L -> "demain à $time"
                        else -> "${date.formatShortFr()} à $time"
                    }
                }
                mirrorMedicationToCloud(savedItem)
            }
            onSaved?.invoke(firstReminderLabel)
            if (onSaved == null) {
                _feedbackMessage.value = if (draft.id == 0L) "Médicament ajouté" else "Traitement mis à jour"
            }
        }
    }

    fun toggleMedicationActive(item: MedicationWithSchedules, isActive: Boolean) {
        viewModelScope.launch {
            medRepo.setMedicationActive(item.medication.id, isActive)
            if (isActive) {
                val updated = item.copy(medication = item.medication.copy(isActive = true))
                alarmScheduler.scheduleNext(updated)
                mirrorMedicationToCloud(updated)
            } else {
                alarmScheduler.cancelForMedication(item.medication.id)
                NotificationHelper.findActiveNotificationsForMedication(app, item.medication.id).forEach { notif ->
                    alarmScheduler.cancelAllPendingForDose(notif.medicationId, notif.dateIso, notif.timeString)
                    NotificationHelper.cancelDoseNotification(app, notif.medicationId, notif.dateIso, notif.timeString)
                }
                mirrorMedicationToCloud(item.copy(medication = item.medication.copy(isActive = false)))
            }
        }
    }

    fun deleteMedication(id: Long) {
        viewModelScope.launch {
            val existing = medRepo.getMedicationById(id)
            alarmScheduler.cancelForMedication(id)
            NotificationHelper.findActiveNotificationsForMedication(app, id).forEach { notif ->
                alarmScheduler.cancelAllPendingForDose(notif.medicationId, notif.dateIso, notif.timeString)
                NotificationHelper.cancelDoseNotification(app, notif.medicationId, notif.dateIso, notif.timeString)
            }
            medRepo.deleteMedication(id)
            com.example.util.MedicationPhotoHelper.deletePhotoFile(existing?.medication?.photoPath)
            val syncId = existing?.medication?.syncId.orEmpty()
            val repo = runCatching { cloudSyncRepo }.getOrNull()
            if (syncId.isNotBlank() && repo?.currentUserIdOrNull() != null) {
                val res = repo.deleteMedicationRemote(syncId)
                handleCloudResult(res, notifyOnError = false)
            }
            _feedbackMessage.value = "Médicament supprimé"
        }
    }

    fun changeHistoryMonth(offset: Int) {
        _historyMonth.value = _historyMonth.value.addMonths(offset)
    }

    fun selectHistoryDate(date: AppDate) {
        _historySelectedDate.value = date
        if (date.year != _historyMonth.value.year || date.month != _historyMonth.value.month) {
            _historyMonth.value = date.firstOfMonth()
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setSoundEnabled(enabled) }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setVibrationEnabled(enabled) }
    }

    fun setSnoozeMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepo.setSnoozeMinutes(minutes) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun dismissBatteryHint() {
        viewModelScope.launch { settingsRepo.setBatteryHintDismissed(true) }
    }

    fun completeOnboarding() {
        viewModelScope.launch { settingsRepo.setOnboardingCompleted(true) }
    }

    fun sendTestNotification() {
        viewModelScope.launch {
            val status = ReminderReliability.checkStatus(app)
            _reliability.value = status
            if (!status.notificationsGranted) {
                _feedbackMessage.value = "Activez d'abord les notifications"
                return@launch
            }
            val currentSettings = settingsRepo.getSettingsOnce()
            val sampleMed = MedicationEntity(
                id = -1L,
                name = "Sauge — Rappel",
                dosage = "500 mg",
                form = MedicationForm.TABLET,
                quantity = "1",
                frequencyType = FrequencyType.DAILY,
                startDateIso = AppDate.today().toIso(),
                durationType = DurationType.CONTINUOUS,
                mealInstruction = MealInstruction.AFTER_MEAL
            )
            NotificationHelper.showDoseNotification(
                context = app,
                medication = sampleMed,
                dateIso = AppDate.today().toIso(),
                timeString = AppTime.now().format(),
                settings = currentSettings,
                isTest = true
            )
            _feedbackMessage.value = "Notification de test envoyée"
        }
    }

    fun onUserAuthenticated(firstName: String = "", lastName: String = "", isSignUp: Boolean = false) {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return
        val repo = runCatching { cloudSyncRepo }.getOrNull() ?: run {
            _syncStatus.value = SyncStatus.OFFLINE
            return
        }
        val uid = user.uid
        val needsFullSetup = activeCloudUid != uid || profileObserverJob?.isActive != true
        activeCloudUid = uid

        if (needsFullSetup) {
            profileObserverJob?.cancel()
            profileObserverJob = viewModelScope.launch {
                repo.observeUserProfile(uid)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        _syncStatus.value = if (isOfflineFirestoreError(error)) {
                            SyncStatus.OFFLINE
                        } else {
                            SyncStatus.ERROR
                        }
                    }
                    .collect { profile ->
                        _userProfile.value = profile
                    }
            }
        }

        viewModelScope.launch {
            val cleanFirst = firstName.trim()
            val cleanLast = lastName.trim()
            val fullInputName = listOf(cleanFirst, cleanLast).filter { it.isNotBlank() }.joinToString(" ")
            if (user.displayName.isNullOrBlank() && fullInputName.isNotBlank()) {
                runCatching {
                    val profileUpdates = userProfileChangeRequest {
                        displayName = fullInputName
                    }
                    user.updateProfile(profileUpdates).await()
                }
            }
            val existingProfile = repo.getUserProfileOnce(uid).getOrNull()
            val email = user.email.orEmpty()
            val displayParts = user.displayName.orEmpty().trim().split(" ", limit = 2)
            val fallbackFirst = displayParts.getOrNull(0).orEmpty()
            val fallbackLast = displayParts.getOrNull(1).orEmpty()

            val profileResult = if (isSignUp && (cleanFirst.isNotBlank() || cleanLast.isNotBlank())) {
                repo.upsertUserProfile(
                    firstName = cleanFirst.ifBlank { fallbackFirst },
                    lastName = cleanLast.ifBlank { fallbackLast },
                    email = email
                )
            } else if (existingProfile == null) {
                repo.upsertUserProfile(
                    firstName = cleanFirst.ifBlank { fallbackFirst },
                    lastName = cleanLast.ifBlank { fallbackLast },
                    email = email
                )
            } else {
                Result.success(Unit)
            }
            if (profileResult.isFailure) {
                val err = profileResult.exceptionOrNull()
                if (err != null && !isOfflineFirestoreError(err)) {
                    _syncStatus.value = SyncStatus.ERROR
                    _feedbackMessage.value = friendlyFirebaseErrorFr(err)
                }
            }
            if (needsFullSetup || _syncStatus.value != SyncStatus.SYNCED) {
                syncNow()
            }
        }
    }

    fun syncNow() {
        val repo = runCatching { cloudSyncRepo }.getOrNull() ?: run {
            _syncStatus.value = SyncStatus.ERROR
            return
        }
        val uid = repo.currentUserIdOrNull() ?: return
        if (_syncStatus.value == SyncStatus.SYNCING) return
        viewModelScope.launch {
            _syncStatus.value = SyncStatus.SYNCING
            val result = repo.syncAndMigrate(uid, medRepo, alarmScheduler)
            if (result.isSuccess) {
                _syncStatus.value = SyncStatus.SYNCED
            } else {
                val err = result.exceptionOrNull()
                _syncStatus.value = if (isOfflineFirestoreError(err)) {
                    SyncStatus.OFFLINE
                } else {
                    SyncStatus.ERROR
                }
                if (err != null) {
                    _feedbackMessage.value = friendlyFirebaseErrorFr(err)
                }
            }
        }
    }

    fun signOut(credentialManager: CredentialManager?, onComplete: () -> Unit = {}) {
        if (_isAccountBusy.value) return
        viewModelScope.launch {
            _isAccountBusy.value = true
            try {
                stopCloudListeners()
                runCatching { cloudSyncRepo.pushAllPendingBeforeSignOut(medRepo) }
                cancelAllLocalAlarmsAndNotifications()
                medRepo.clearAllLocalData()
                _syncStatus.value = SyncStatus.IDLE
                performSignOut(credentialManager)
                _selectedTab.value = AppTab.TODAY
                onComplete()
            } finally {
                _isAccountBusy.value = false
            }
        }
    }

    fun deleteAccount(credentialManager: CredentialManager?, onComplete: () -> Unit = {}) {
        if (_isAccountBusy.value) return
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return
        val uid = user.uid
        viewModelScope.launch {
            _isAccountBusy.value = true
            try {
                stopCloudListeners()
                // Attempt cloud deletion first while auth token is valid, then delete auth user.
                val deleteCloud = cloudSyncRepo.deleteAllCloudUserData(uid)
                if (deleteCloud.isFailure) {
                    val err = deleteCloud.exceptionOrNull()
                    _feedbackMessage.value = if (err != null) friendlyFirebaseErrorFr(err)
                    else "Suppression impossible pour le moment."
                    return@launch
                }
                try {
                    user.delete().await()
                } catch (e: FirebaseAuthRecentLoginRequiredException) {
                    // Restore local data back to Firestore so the user doesn't lose data when re-auth is required
                    runCatching { cloudSyncRepo.pushAllPendingBeforeSignOut(medRepo) }
                    _feedbackMessage.value = "Reconnectez-vous puis réessayez de supprimer votre compte."
                    return@launch
                } catch (e: Exception) {
                    runCatching { cloudSyncRepo.pushAllPendingBeforeSignOut(medRepo) }
                    _feedbackMessage.value = friendlyFirebaseErrorFr(e)
                    return@launch
                }
                cancelAllLocalAlarmsAndNotifications()
                medRepo.clearAllLocalData()
                _syncStatus.value = SyncStatus.IDLE
                performSignOut(credentialManager)
                _selectedTab.value = AppTab.TODAY
                onComplete()
            } finally {
                _isAccountBusy.value = false
            }
        }
    }

    private fun stopCloudListeners() {
        profileObserverJob?.cancel()
        profileObserverJob = null
        activeCloudUid = null
        _userProfile.value = null
    }

    private suspend fun cancelAllLocalAlarmsAndNotifications() {
        val allMeds = medRepo.getAllMedicationsOnce()
        allMeds.forEach { item ->
            alarmScheduler.cancelForMedication(item.medication.id)
            NotificationHelper.findActiveNotificationsForMedication(app, item.medication.id).forEach { notif ->
                alarmScheduler.cancelAllPendingForDose(notif.medicationId, notif.dateIso, notif.timeString)
                NotificationHelper.cancelDoseNotification(app, notif.medicationId, notif.dateIso, notif.timeString)
            }
        }
    }

    private fun handleCloudResult(result: Result<Unit>, notifyOnError: Boolean) {
        if (result.isSuccess) {
            _syncStatus.value = SyncStatus.SYNCED
        } else {
            val err = result.exceptionOrNull()
            _syncStatus.value = if (isOfflineFirestoreError(err)) {
                SyncStatus.OFFLINE
            } else {
                SyncStatus.ERROR
            }
            if (notifyOnError && err != null && !isOfflineFirestoreError(err)) {
                _feedbackMessage.value = friendlyFirebaseErrorFr(err)
            }
        }
    }

    private fun mirrorMedicationToCloud(item: MedicationWithSchedules) {
        val repo = runCatching { cloudSyncRepo }.getOrNull() ?: return
        if (repo.currentUserIdOrNull() == null) return
        viewModelScope.launch {
            val syncId = item.medication.syncId.ifBlank { medRepo.ensureSyncId(item.medication.id) }
            val updated = item.copy(medication = item.medication.copy(syncId = syncId))
            val result = repo.pushMedication(updated)
            handleCloudResult(result, notifyOnError = true)
        }
    }

    private fun mirrorIntakeLogToCloud(
        medicationId: Long,
        dateIso: String,
        scheduleTime: String,
        status: IntakeStatus
    ) {
        val repo = runCatching { cloudSyncRepo }.getOrNull() ?: return
        if (repo.currentUserIdOrNull() == null) return
        viewModelScope.launch {
            val syncId = medRepo.ensureSyncId(medicationId)
            val result = if (status == IntakeStatus.PENDING) {
                repo.deleteIntakeLogRemote(syncId, dateIso, scheduleTime)
            } else {
                repo.pushIntakeLog(syncId, dateIso, scheduleTime, status, System.currentTimeMillis())
            }
            handleCloudResult(result, notifyOnError = false)
        }
    }

    override fun onCleared() {
        stopCloudListeners()
        super.onCleared()
    }
}
