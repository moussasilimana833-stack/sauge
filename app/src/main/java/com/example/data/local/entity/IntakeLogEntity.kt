package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.IntakeStatus

@Entity(
    tableName = "intake_logs",
    foreignKeys = [
        ForeignKey(
            entity = MedicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["medicationId", "scheduledDateIso", "scheduleTime"], unique = true),
        Index(value = ["scheduledDateIso"])
    ]
)
data class IntakeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val medicationId: Long,
    /** Date of the planned dose in YYYY-MM-DD */
    val scheduledDateIso: String,
    /** Planned time HH:mm */
    val scheduleTime: String,
    val status: IntakeStatus,
    /** Actual timestamp when the user tapped Pris / Ignorer */
    val actionTimestamp: Long = System.currentTimeMillis()
)
