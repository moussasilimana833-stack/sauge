package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.alarm.AlarmScheduler
import com.example.data.model.AppTime
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationWithSchedules
import com.example.data.repository.MedicationRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        createConfiguredFirestore(context.applicationContext)
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Utilisateur non connecté.")
    }

    fun currentUserIdOrNull(): String? = auth.currentUser?.uid?.takeIf { it.isNotBlank() }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun medsCol(uid: String) = userDoc(uid).collection("medications")
    private fun logsCol(uid: String) = userDoc(uid).collection("intake_logs")

    fun observeUserProfile(uid: String): Flow<UserProfileCloud?> = flow {
        if (uid.isBlank()) return@flow
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap -> snap.toObject(UserProfileCloud::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getUserProfileOnce(uid: String): Result<UserProfileCloud?> {
        val path = "users/$uid"
        return try {
            val snap = userDoc(uid).get().await()
            val profile = snap.toObject(UserProfileCloud::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * Creates or updates the user profile under users/{uid}.
     * NEVER stores passwords in Firestore.
     */
    suspend fun upsertUserProfile(
        firstName: String,
        lastName: String,
        email: String
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid"
        val cleanFirst = firstName.trim().take(80)
        val cleanLast = lastName.trim().take(80)
        val cleanEmail = email.trim().take(200)
        return try {
            val docRef = userDoc(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "firstName" to cleanFirst,
                        "lastName" to cleanLast,
                        "email" to cleanEmail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "firstName" to cleanFirst,
                        "lastName" to cleanLast,
                        "email" to cleanEmail,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushMedication(item: MedicationWithSchedules): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        val med = item.medication
        val syncId = med.syncId.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        val path = "users/$uid/medications/$syncId"
        return try {
            val docRef = medsCol(uid).document(syncId)
            val existing = docRef.get().await()
            val scheduleTimes = item.sortedTimes.map { it.format() }.distinct().take(24)

            if (existing.exists()) {
                val updatePayload = buildMap<String, Any> {
                    put("name", med.name.trim().take(120).ifEmpty { "Médicament" })
                    put("dosage", med.dosage.trim().take(80))
                    put("form", med.form.name)
                    put("quantity", med.quantity.trim().take(30).ifEmpty { "1" })
                    put("frequencyType", med.frequencyType.name)
                    put("daysOfWeekCsv", med.daysOfWeekCsv.take(30))
                    put("intervalDays", med.intervalDays.coerceIn(1, 365))
                    put("startDateIso", med.startDateIso.take(10))
                    put("durationType", med.durationType.name)
                    med.durationDays?.coerceIn(1, 3650)?.let { put("durationDays", it) }
                    med.endDateIso?.takeIf { it.length == 10 }?.let { put("endDateIso", it) }
                    put("mealInstruction", med.mealInstruction.name)
                    put("active", med.isActive)
                    put("scheduleTimes", scheduleTimes)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updatePayload).await()
            } else {
                val createPayload = buildMap<String, Any> {
                    put("userId", uid)
                    put("name", med.name.trim().take(120).ifEmpty { "Médicament" })
                    put("dosage", med.dosage.trim().take(80))
                    put("form", med.form.name)
                    put("quantity", med.quantity.trim().take(30).ifEmpty { "1" })
                    put("frequencyType", med.frequencyType.name)
                    put("daysOfWeekCsv", med.daysOfWeekCsv.take(30))
                    put("intervalDays", med.intervalDays.coerceIn(1, 365))
                    put("startDateIso", med.startDateIso.take(10))
                    put("durationType", med.durationType.name)
                    med.durationDays?.coerceIn(1, 3650)?.let { put("durationDays", it) }
                    med.endDateIso?.takeIf { it.length == 10 }?.let { put("endDateIso", it) }
                    put("mealInstruction", med.mealInstruction.name)
                    put("active", med.isActive)
                    put("scheduleTimes", scheduleTimes)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMedicationRemote(syncId: String): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        if (syncId.isBlank()) return Result.success(Unit)
        val path = "users/$uid/medications/$syncId"
        return try {
            medsCol(uid).document(syncId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pushIntakeLog(
        medicationSyncId: String,
        scheduledDateIso: String,
        scheduleTime: String,
        status: IntakeStatus,
        actionTimestampMs: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        if (medicationSyncId.isBlank()) return Result.success(Unit)
        val docId = intakeLogDocId(medicationSyncId, scheduledDateIso, scheduleTime)
        val path = "users/$uid/intake_logs/$docId"
        return try {
            val docRef = logsCol(uid).document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "status" to status.name,
                        "actionTimestampMs" to actionTimestampMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "medicationSyncId" to medicationSyncId,
                        "scheduledDateIso" to scheduledDateIso.take(10),
                        "scheduleTime" to scheduleTime.take(5),
                        "status" to status.name,
                        "actionTimestampMs" to actionTimestampMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteIntakeLogRemote(
        medicationSyncId: String,
        scheduledDateIso: String,
        scheduleTime: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        if (medicationSyncId.isBlank()) return Result.success(Unit)
        val docId = intakeLogDocId(medicationSyncId, scheduledDateIso, scheduleTime)
        val path = "users/$uid/intake_logs/$docId"
        return try {
            logsCol(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Migrates any existing local Room medications & intake logs to users/{uid} WITHOUT duplicates,
     * pulls remote cloud data back into Room (for reinstall/new phone), and reschedules local alarms.
     */
    suspend fun syncAndMigrate(
        uid: String,
        medRepo: MedicationRepository,
        alarmScheduler: AlarmScheduler
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            if (auth.currentUser?.uid != uid) {
                return Result.failure(IllegalStateException("Session modifiée."))
            }

            // 1. Ensure every existing local medication has a stable UUID syncId
            val localMedsInitial = medRepo.getAllMedicationsOnce().map { item ->
                if (item.medication.syncId.isBlank()) {
                    val assigned = medRepo.ensureSyncId(item.medication.id)
                    item.copy(medication = item.medication.copy(syncId = assigned))
                } else {
                    item
                }
            }

            // 2. Fetch current cloud medications & logs
            val remoteMedsSnap = medsCol(uid).get().await()
            val remoteMeds = remoteMedsSnap.toObjects(
                MedicationCloud::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val remoteMedBySyncId = remoteMeds.associateBy { it.id }

            // Build natural signature to deduplicate local pre-auth entries against cloud entries
            fun signature(name: String, startIso: String, times: List<String>): String =
                "${name.trim().lowercase()}|$startIso|${times.sorted().joinToString(",")}"

            val remoteSigToId = remoteMeds.associate { m ->
                signature(m.name, m.startDateIso, m.scheduleTimes) to m.id
            }

            // 3. Push local medications that don't already exist on cloud (deduplicating by signature)
            val localIdToSyncId = mutableMapOf<Long, String>()
            for (local in localMedsInitial) {
                val localSig = signature(
                    local.medication.name,
                    local.medication.startDateIso,
                    local.sortedTimes.map { it.format() }
                )
                val matchingRemoteId = remoteSigToId[localSig]
                if (matchingRemoteId != null && local.medication.syncId != matchingRemoteId) {
                    medRepo.setSyncId(local.medication.id, matchingRemoteId)
                    localIdToSyncId[local.medication.id] = matchingRemoteId
                } else {
                    localIdToSyncId[local.medication.id] = local.medication.syncId
                    if (!remoteMedBySyncId.containsKey(local.medication.syncId)) {
                        pushMedication(local)
                    }
                }
            }

            // 4. Push local intake logs not yet present on cloud
            val remoteLogsSnap = logsCol(uid).get().await()
            val remoteLogs = remoteLogsSnap.toObjects(
                IntakeLogCloud::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val remoteLogMap = remoteLogs.associateBy { it.id }

            val localLogs = medRepo.getAllLogsOnce()
            for (log in localLogs) {
                val medSyncId = localIdToSyncId[log.medicationId] ?: continue
                val docId = intakeLogDocId(medSyncId, log.scheduledDateIso, log.scheduleTime)
                val remote = remoteLogMap[docId]
                if (remote == null || log.actionTimestamp > remote.actionTimestampMs) {
                    pushIntakeLog(medSyncId, log.scheduledDateIso, log.scheduleTime, log.status, log.actionTimestamp)
                }
            }

            // 5. Pull remote medications down into Room (for new phone / reinstall)
            val syncIdToLocalId = mutableMapOf<String, Long>()
            for (remote in remoteMeds) {
                val existingLocal = medRepo.getBySyncId(remote.id)
                val entity = remote.toLocalEntity(
                    existingLocalId = existingLocal?.medication?.id ?: 0L,
                    existingPhotoPath = existingLocal?.medication?.photoPath
                )
                val savedLocalId = medRepo.saveMedication(entity, remote.parsedTimes())
                syncIdToLocalId[remote.id] = savedLocalId
            }

            // Ensure map also includes any newly-pushed local-only medications
            localIdToSyncId.forEach { (localId, syncId) ->
                if (!syncIdToLocalId.containsKey(syncId)) {
                    syncIdToLocalId[syncId] = localId
                }
            }

            // 6. Pull remote intake logs into Room (most recent timestamp wins)
            for (remoteLog in remoteLogs) {
                val localMedId = syncIdToLocalId[remoteLog.medicationSyncId] ?: continue
                medRepo.recordIntakeFromCloud(
                    medicationId = localMedId,
                    dateIso = remoteLog.scheduledDateIso,
                    scheduleTime = remoteLog.scheduleTime,
                    status = remoteLog.parsedStatus(),
                    actionTimestamp = remoteLog.actionTimestampMs
                )
            }

            // 7. Reprogram all local alarms so reminders work immediately on new device
            val active = medRepo.getActiveMedicationsOnce()
            alarmScheduler.rescheduleAll(active)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Pushes all local records before sign-out so nothing is lost when local DB is cleared.
     */
    suspend fun pushAllPendingBeforeSignOut(medRepo: MedicationRepository): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        return try {
            val allMeds = medRepo.getAllMedicationsOnce()
            val localIdToSyncId = mutableMapOf<Long, String>()
            for (item in allMeds) {
                val syncId = if (item.medication.syncId.isBlank()) {
                    medRepo.ensureSyncId(item.medication.id)
                } else {
                    item.medication.syncId
                }
                localIdToSyncId[item.medication.id] = syncId
                val updated = item.copy(medication = item.medication.copy(syncId = syncId))
                pushMedication(updated).getOrThrow()
            }
            val logs = medRepo.getAllLogsOnce()
            for (log in logs) {
                val syncId = localIdToSyncId[log.medicationId] ?: continue
                pushIntakeLog(syncId, log.scheduledDateIso, log.scheduleTime, log.status, log.actionTimestamp).getOrThrow()
            }
            // Wait briefly for Firestore pending local writes to reach server when online
            runCatching { db.waitForPendingWrites().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    /**
     * Deletes all cloud documents owned by [uid] under users/{uid}.
     */
    suspend fun deleteAllCloudUserData(uid: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            val logsSnap = logsCol(uid).get().await()
            logsSnap.documents.forEach { it.reference.delete().await() }

            val medsSnap = medsCol(uid).get().await()
            medsSnap.documents.forEach { it.reference.delete().await() }

            userDoc(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun intakeLogDocId(medicationSyncId: String, dateIso: String, timeString: String): String {
            return "${medicationSyncId}_${dateIso}_${timeString.replace(":", "")}"
        }

        private fun createConfiguredFirestore(appContext: Context): FirebaseFirestore {
            val dbId = appContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            runCatching {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder().build()
                    )
                    .build()
                db.firestoreSettings = settings
            }
            return db
        }
    }
}
