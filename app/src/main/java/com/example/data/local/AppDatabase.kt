package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.IntakeLogDao
import com.example.data.local.dao.MedicationDao
import com.example.data.local.entity.IntakeLogEntity
import com.example.data.local.entity.MedicationEntity
import com.example.data.local.entity.ScheduleTimeEntity
import com.example.data.model.DurationType
import com.example.data.model.FrequencyType
import com.example.data.model.IntakeStatus
import com.example.data.model.MealInstruction
import com.example.data.model.MedicationForm

class SaugeTypeConverters {
    @TypeConverter fun fromForm(value: MedicationForm): String = value.name
    @TypeConverter fun toForm(value: String): MedicationForm =
        runCatching { MedicationForm.valueOf(value) }.getOrDefault(MedicationForm.TABLET)

    @TypeConverter fun fromFrequency(value: FrequencyType): String = value.name
    @TypeConverter fun toFrequency(value: String): FrequencyType =
        runCatching { FrequencyType.valueOf(value) }.getOrDefault(FrequencyType.DAILY)

    @TypeConverter fun fromDuration(value: DurationType): String = value.name
    @TypeConverter fun toDuration(value: String): DurationType =
        runCatching { DurationType.valueOf(value) }.getOrDefault(DurationType.CONTINUOUS)

    @TypeConverter fun fromMeal(value: MealInstruction): String = value.name
    @TypeConverter fun toMeal(value: String): MealInstruction =
        runCatching { MealInstruction.valueOf(value) }.getOrDefault(MealInstruction.NONE)

    @TypeConverter fun fromStatus(value: IntakeStatus): String = value.name
    @TypeConverter fun toStatus(value: String): IntakeStatus =
        runCatching { IntakeStatus.valueOf(value) }.getOrDefault(IntakeStatus.PENDING)
}

@Database(
    entities = [
        MedicationEntity::class,
        ScheduleTimeEntity::class,
        IntakeLogEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(SaugeTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicationDao(): MedicationDao
    abstract fun intakeLogDao(): IntakeLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medications ADD COLUMN photoPath TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medications ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "sauge_medications.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
