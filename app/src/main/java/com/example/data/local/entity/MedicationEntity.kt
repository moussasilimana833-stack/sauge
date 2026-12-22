package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AppDate
import com.example.data.model.DurationType
import com.example.data.model.FrequencyType
import com.example.data.model.MealInstruction
import com.example.data.model.MedicationForm

@Entity(tableName = "medications")
data class MedicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val dosage: String,
    val form: MedicationForm,
    val quantity: String,
    val frequencyType: FrequencyType,
    /** Comma-separated ISO day numbers (1=Lun..7=Dim) when frequencyType == WEEKLY_DAYS */
    val daysOfWeekCsv: String = "",
    /** Interval in days (>= 1) when frequencyType == INTERVAL_DAYS */
    val intervalDays: Int = 1,
    /** Start date in YYYY-MM-DD */
    val startDateIso: String,
    val durationType: DurationType,
    /** Used when durationType == DAYS_COUNT */
    val durationDays: Int? = null,
    /** Inclusive end date in YYYY-MM-DD (computed for DAYS_COUNT, explicit for END_DATE, null for CONTINUOUS) */
    val endDateIso: String? = null,
    val mealInstruction: MealInstruction = MealInstruction.NONE,
    val isActive: Boolean = true,
    val photoPath: String? = null,
    val syncId: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun parsedDaysOfWeek(): Set<Int> {
        if (daysOfWeekCsv.isBlank()) return emptySet()
        return daysOfWeekCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
    }

    fun effectiveEndDate(): AppDate? = endDateIso?.takeIf { it.isNotBlank() }?.let(AppDate::fromIso)

    fun isScheduledOn(date: AppDate): Boolean {
        val start = AppDate.fromIso(startDateIso)
        if (date < start) return false
        val end = effectiveEndDate()
        if (end != null && date > end) return false

        return when (frequencyType) {
            FrequencyType.DAILY -> true
            FrequencyType.WEEKLY_DAYS -> parsedDaysOfWeek().contains(date.dayOfWeekIso())
            FrequencyType.INTERVAL_DAYS -> {
                val step = intervalDays.coerceAtLeast(1).toLong()
                val diff = start.daysUntil(date)
                diff >= 0L && (diff % step == 0L)
            }
        }
    }

    fun isFinished(today: AppDate = AppDate.today()): Boolean {
        val end = effectiveEndDate() ?: return false
        return today > end
    }

    /** Remaining inclusive days until end date (null for continuous treatment). */
    fun remainingDays(today: AppDate = AppDate.today()): Int? {
        val end = effectiveEndDate() ?: return null
        val diff = today.daysUntil(end).toInt()
        return diff.coerceAtLeast(0)
    }

    /** Visual progress ratio 0f..1f for finite treatments (null for continuous). */
    fun treatmentProgress(today: AppDate = AppDate.today()): Float? {
        val end = effectiveEndDate() ?: return null
        val start = AppDate.fromIso(startDateIso)
        val total = (start.daysUntil(end) + 1L).coerceAtLeast(1L).toFloat()
        val elapsed = (start.daysUntil(today) + 1L).coerceIn(0L, total.toLong()).toFloat()
        return (elapsed / total).coerceIn(0.08f, 1f)
    }

    fun frequencySummaryFr(): String {
        return when (frequencyType) {
            FrequencyType.DAILY -> "Tous les jours"
            FrequencyType.WEEKLY_DAYS -> {
                val days = parsedDaysOfWeek().sorted()
                if (days.size == 7) "Tous les jours"
                else if (days.isEmpty()) "Aucun jour"
                else days.joinToString(", ") { AppDate.FRENCH_DAYS_SHORT[it - 1] }
            }
            FrequencyType.INTERVAL_DAYS -> {
                if (intervalDays <= 1) "Tous les jours" else "Tous les $intervalDays jours"
            }
        }
    }
}
