package com.example.data.model

import java.util.Calendar
import java.util.Locale
import kotlin.math.floor

/**
 * Lightweight, immutable calendar date compatible with API 24+ (no java.time desugaring needed).
 * [month] is 1..12, [day] is 1..31.
 */
data class AppDate(
    val year: Int,
    val month: Int,
    val day: Int
) : Comparable<AppDate> {

    fun toIso(): String = String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, day)

    fun toCalendar(hour: Int = 0, minute: Int = 0, second: Int = 0): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }
    }

    /** ISO day of week: 1 = Lundi ... 7 = Dimanche */
    fun dayOfWeekIso(): Int {
        val cal = toCalendar(hour = 12)
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
        }
    }

    fun addDays(days: Int): AppDate {
        val cal = toCalendar(hour = 12)
        cal.add(Calendar.DAY_OF_YEAR, days)
        return fromCalendar(cal)
    }

    /** Exact integer day number using Howard Hinnant's civil-to-days algorithm (DST-safe). */
    fun toEpochDay(): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val m = month.toLong()
        val doy = (153L * (m + if (m > 2) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    fun daysUntil(other: AppDate): Long = other.toEpochDay() - this.toEpochDay()

    fun formatLongFr(): String {
        val dayName = FRENCH_DAYS_FULL[dayOfWeekIso() - 1]
        val monthName = FRENCH_MONTHS_FULL[month - 1]
        return "$dayName $day $monthName"
    }

    fun formatShortFr(): String {
        val monthName = FRENCH_MONTHS_SHORT[month - 1]
        return "$day $monthName"
    }

    fun formatNumericFr(): String =
        String.format(Locale.FRANCE, "%02d/%02d/%04d", day, month, year)

    fun formatMonthYearFr(): String {
        return "${FRENCH_MONTHS_FULL[month - 1].replaceFirstChar { it.uppercaseChar() }} $year"
    }

    fun daysInMonth(): Int {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun firstOfMonth(): AppDate = copy(day = 1)

    fun addMonths(offset: Int): AppDate {
        val totalMonths = year * 12 + (month - 1) + offset
        val newYear = floor(totalMonths / 12.0).toInt()
        val newMonth = ((totalMonths % 12) + 12) % 12 + 1
        return AppDate(newYear, newMonth, 1)
    }

    override fun compareTo(other: AppDate): Int {
        return compareValuesBy(this, other, AppDate::year, AppDate::month, AppDate::day)
    }

    companion object {
        val FRENCH_DAYS_FULL = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
        val FRENCH_DAYS_SHORT = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")
        val FRENCH_DAYS_INITIAL = listOf("L", "M", "M", "J", "V", "S", "D")
        val FRENCH_MONTHS_FULL = listOf(
            "janvier", "février", "mars", "avril", "mai", "juin",
            "juillet", "août", "septembre", "octobre", "novembre", "décembre"
        )
        val FRENCH_MONTHS_SHORT = listOf(
            "janv.", "févr.", "mars", "avr.", "mai", "juin",
            "juil.", "août", "sept.", "oct.", "nov.", "déc."
        )

        fun today(): AppDate = fromCalendar(Calendar.getInstance())

        fun fromCalendar(cal: Calendar): AppDate = AppDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )

        fun fromIso(iso: String): AppDate {
            val parts = iso.split("-")
            if (parts.size != 3) return today()
            return AppDate(
                year = parts[0].toIntOrNull() ?: return today(),
                month = (parts[1].toIntOrNull() ?: return today()).coerceIn(1, 12),
                day = (parts[2].toIntOrNull() ?: return today()).coerceIn(1, 31)
            )
        }
    }
}

data class AppTime(
    val hour: Int,
    val minute: Int
) : Comparable<AppTime> {
    fun format(): String = String.format(Locale.ROOT, "%02d:%02d", hour, minute)

    fun formatFr(): String = String.format(Locale.FRANCE, "%02d:%02d", hour, minute)

    fun minutesOfDay(): Int = hour * 60 + minute

    override fun compareTo(other: AppTime): Int =
        compareValuesBy(this, other, AppTime::hour, AppTime::minute)

    companion object {
        fun now(): AppTime {
            val cal = Calendar.getInstance()
            return AppTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        }

        fun fromString(value: String): AppTime {
            val parts = value.split(":")
            if (parts.size != 2) return AppTime(8, 0)
            return AppTime(
                hour = (parts[0].toIntOrNull() ?: 8).coerceIn(0, 23),
                minute = (parts[1].toIntOrNull() ?: 0).coerceIn(0, 59)
            )
        }
    }
}

fun formatTimeMillisFr(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return String.format(
        Locale.FRANCE,
        "%02d:%02d",
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE)
    )
}
