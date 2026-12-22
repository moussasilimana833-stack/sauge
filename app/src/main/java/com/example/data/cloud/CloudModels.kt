package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.local.entity.MedicationEntity
import com.example.data.model.AppTime
import com.example.data.model.DurationType
import com.example.data.model.FrequencyType
import com.example.data.model.IntakeStatus
import com.example.data.model.MealInstruction
import com.example.data.model.MedicationForm
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val fullName: String
        get() = listOf(firstName.trim(), lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")
}

@Keep
@IgnoreExtraProperties
data class MedicationCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val dosage: String = "",
    val form: String = MedicationForm.TABLET.name,
    val quantity: String = "1",
    val frequencyType: String = FrequencyType.DAILY.name,
    val daysOfWeekCsv: String = "",
    val intervalDays: Long = 1L,
    val startDateIso: String = "",
    val durationType: String = DurationType.CONTINUOUS.name,
    val durationDays: Long? = null,
    val endDateIso: String? = null,
    val mealInstruction: String = MealInstruction.NONE.name,
    val active: Boolean = true,
    val scheduleTimes: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toLocalEntity(existingLocalId: Long = 0L, existingPhotoPath: String? = null): MedicationEntity {
        val parsedForm = enumValues<MedicationForm>().firstOrNull { it.name == form } ?: MedicationForm.TABLET
        val parsedFreq = enumValues<FrequencyType>().firstOrNull { it.name == frequencyType } ?: FrequencyType.DAILY
        val parsedDur = enumValues<DurationType>().firstOrNull { it.name == durationType } ?: DurationType.CONTINUOUS
        val parsedMeal = enumValues<MealInstruction>().firstOrNull { it.name == mealInstruction } ?: MealInstruction.NONE
        return MedicationEntity(
            id = existingLocalId,
            name = name,
            dosage = dosage,
            form = parsedForm,
            quantity = quantity.ifBlank { "1" },
            frequencyType = parsedFreq,
            daysOfWeekCsv = daysOfWeekCsv,
            intervalDays = intervalDays.toInt().coerceIn(1, 365),
            startDateIso = startDateIso,
            durationType = parsedDur,
            durationDays = durationDays?.toInt()?.coerceIn(1, 3650),
            endDateIso = endDateIso?.takeIf { it.length == 10 },
            mealInstruction = parsedMeal,
            isActive = active,
            photoPath = existingPhotoPath,
            syncId = id
        )
    }

    fun parsedTimes(): List<AppTime> =
        scheduleTimes.mapNotNull { raw ->
            val parts = raw.split(":")
            if (parts.size == 2) {
                val h = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                if (h != null && m != null && h in 0..23 && m in 0..59) AppTime(h, m) else null
            } else null
        }.distinct().sorted()
}

@Keep
@IgnoreExtraProperties
data class IntakeLogCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val medicationSyncId: String = "",
    val scheduledDateIso: String = "",
    val scheduleTime: String = "",
    val status: String = IntakeStatus.PENDING.name,
    val actionTimestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): IntakeStatus =
        enumValues<IntakeStatus>().firstOrNull { it.name == status } ?: IntakeStatus.PENDING
}
