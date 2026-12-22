package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppDate
import com.example.data.model.DayAdherenceSummary
import com.example.data.model.IntakeStatus
import com.example.data.model.ScheduledDoseUi
import com.example.ui.components.MonochromeCard
import com.example.ui.state.MonthAdherenceSummary
import com.example.ui.theme.HeroNumberStyle
import com.example.ui.theme.LocalSaugeColors
import com.example.util.MedicationPhotoCircle
import kotlin.math.roundToInt

private enum class HistoryPeriod(val labelFr: String) {
    WEEK("Semaine"),
    MONTH("Mois"),
    YEAR("Année")
}

private val FRENCH_MONTHS_SHORT_CAP = listOf(
    "Janv", "Févr", "Mars", "Avr", "Mai", "Juin",
    "Juil", "Août", "Sept", "Oct", "Nov", "Déc"
)

@Composable
fun HistoryScreen(
    todayDate: AppDate,
    monthAnchor: AppDate,
    selectedDate: AppDate,
    adherenceMap: Map<String, DayAdherenceSummary>,
    currentWeekDoses: List<ScheduledDoseUi>,
    last7DaysDoses: List<ScheduledDoseUi>,
    selectedDayDoses: List<ScheduledDoseUi>,
    yearMonthSummaries: List<MonthAdherenceSummary>,
    onChangeMonth: (Int) -> Unit,
    onSelectDate: (AppDate) -> Unit,
    onToggleDoseTaken: (ScheduledDoseUi) -> Unit,
    modifier: Modifier = Modifier
) {
    val saugeColors = LocalSaugeColors.current
    var period by remember { mutableStateOf(HistoryPeriod.WEEK) }
    var selectedWeekDay by remember { mutableStateOf<AppDate?>(null) }
    var hasSelectedMonthDay by remember { mutableStateOf(false) }

    val weekMonday = remember(todayDate) {
        todayDate.addDays(-(todayDate.dayOfWeekIso() - 1))
    }
    val weekDates = remember(weekMonday) {
        (0..6).map { weekMonday.addDays(it) }
    }
    val weekByIso = remember(currentWeekDoses) {
        currentWeekDoses.groupBy { it.dateIso }
    }

    // Percentage and subtitle calculated strictly from real Room data
    val (percentage, periodSubtitle) = remember(
        period,
        currentWeekDoses,
        adherenceMap,
        yearMonthSummaries
    ) {
        when (period) {
            HistoryPeriod.WEEK -> {
                val evaluated = currentWeekDoses.filter { it.status != IntakeStatus.PENDING }
                val taken = evaluated.count { it.status == IntakeStatus.TAKEN }
                val pct = if (evaluated.isEmpty()) null
                else ((taken.toFloat() / evaluated.size.toFloat()) * 100f).roundToInt()
                val sub = if (pct == null) "Aucune prise enregistrée cette semaine"
                else "des prises faites cette semaine"
                pct to sub
            }
            HistoryPeriod.MONTH -> {
                val values = adherenceMap.values
                val taken = values.sumOf { it.takenCount }
                val evaluated = values.sumOf { it.takenCount + it.skippedCount + it.missedCount }
                val pct = if (evaluated == 0) null
                else ((taken.toFloat() / evaluated.toFloat()) * 100f).roundToInt()
                val sub = if (pct == null) "Aucune prise enregistrée ce mois-ci"
                else "des prises faites ce mois-ci"
                pct to sub
            }
            HistoryPeriod.YEAR -> {
                val taken = yearMonthSummaries.sumOf { it.takenCount }
                val evaluated = yearMonthSummaries.sumOf { it.evaluatedCount }
                val pct = if (evaluated == 0) null
                else ((taken.toFloat() / evaluated.toFloat()) * 100f).roundToInt()
                val sub = if (pct == null) "Aucune prise enregistrée cette année"
                else "des prises faites cette année"
                pct to sub
            }
        }
    }

    val displayedDoses = remember(
        period,
        selectedWeekDay,
        hasSelectedMonthDay,
        selectedDate,
        monthAnchor,
        currentWeekDoses,
        last7DaysDoses,
        selectedDayDoses
    ) {
        when (period) {
            HistoryPeriod.WEEK -> {
                val picked = selectedWeekDay
                if (picked != null) {
                    currentWeekDoses
                        .filter { it.dateIso == picked.toIso() }
                        .sortedByDescending { it.minutesOfDay }
                } else {
                    currentWeekDoses
                        .filter { it.status != IntakeStatus.PENDING }
                        .sortedWith(
                            compareByDescending<ScheduledDoseUi> { it.dateIso }
                                .thenByDescending { it.minutesOfDay }
                        )
                }
            }
            HistoryPeriod.MONTH -> {
                if (hasSelectedMonthDay && selectedDate.year == monthAnchor.year && selectedDate.month == monthAnchor.month) {
                    selectedDayDoses.sortedByDescending { it.minutesOfDay }
                } else {
                    val prefix = String.format(java.util.Locale.ROOT, "%04d-%02d-", monthAnchor.year, monthAnchor.month)
                    val recentInMonth = last7DaysDoses
                        .filter { it.dateIso.startsWith(prefix) && it.status != IntakeStatus.PENDING }
                        .sortedWith(
                            compareByDescending<ScheduledDoseUi> { it.dateIso }
                                .thenByDescending { it.minutesOfDay }
                        )
                    recentInMonth.ifEmpty {
                        if (selectedDate.year == monthAnchor.year && selectedDate.month == monthAnchor.month) {
                            selectedDayDoses.sortedByDescending { it.minutesOfDay }
                        } else emptyList()
                    }
                }
            }
            HistoryPeriod.YEAR -> {
                val yearPrefix = "${monthAnchor.year}-"
                last7DaysDoses
                    .filter { it.dateIso.startsWith(yearPrefix) && it.status != IntakeStatus.PENDING }
                    .sortedWith(
                        compareByDescending<ScheduledDoseUi> { it.dateIso }
                            .thenByDescending { it.minutesOfDay }
                    )
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 560.dp)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 24.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Bold large title only (exact match to screenshot)
        item(key = "header") {
            Text(
                text = "Historique",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.0).sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Segmented filter: Semaine / Mois / Année
        item(key = "period_filter") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HistoryPeriod.entries.forEach { option ->
                        val selected = period == option
                        val bg by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                            animationSpec = tween(180),
                            label = "history_period_bg"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(50))
                                .background(bg)
                                .clickable {
                                    period = option
                                    if (option != HistoryPeriod.WEEK) {
                                        selectedWeekDay = null
                                    }
                                    if (option != HistoryPeriod.MONTH) {
                                        hasSelectedMonthDay = false
                                    }
                                }
                                .testTag("history_filter_${option.labelFr}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.labelFr,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Oversized centered percentage + concise subtitle
        item(key = "hero_percentage") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (percentage != null) "$percentage %" else "—",
                    style = HeroNumberStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("history_hero_percentage")
                )
                Text(
                    text = periodSubtitle,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        // White rounded indicators card adapting to Semaine / Mois / Année
        item(key = "indicators_card") {
            when (period) {
                HistoryPeriod.WEEK -> WeekDotsCard(
                    weekDates = weekDates,
                    todayDate = todayDate,
                    weekByIso = weekByIso,
                    selectedDay = selectedWeekDay,
                    missedColor = saugeColors.missed,
                    onToggleDay = { date ->
                        selectedWeekDay = if (selectedWeekDay == date) null else date
                    }
                )
                HistoryPeriod.MONTH -> MonthDotsCard(
                    monthAnchor = monthAnchor,
                    todayDate = todayDate,
                    selectedDate = if (hasSelectedMonthDay) selectedDate else null,
                    adherenceMap = adherenceMap,
                    missedColor = saugeColors.missed,
                    onChangeMonth = { delta ->
                        hasSelectedMonthDay = false
                        onChangeMonth(delta)
                    },
                    onSelectDate = { date ->
                        if (hasSelectedMonthDay && selectedDate == date) {
                            hasSelectedMonthDay = false
                        } else {
                            hasSelectedMonthDay = true
                            onSelectDate(date)
                        }
                    }
                )
                HistoryPeriod.YEAR -> YearDotsCard(
                    year = monthAnchor.year,
                    todayDate = todayDate,
                    summaries = yearMonthSummaries,
                    missedColor = saugeColors.missed,
                    onChangeYear = { delta -> onChangeMonth(delta * 12) },
                    onSelectMonth = { month ->
                        val offset = month - monthAnchor.month
                        if (offset != 0) onChangeMonth(offset)
                        hasSelectedMonthDay = false
                        period = HistoryPeriod.MONTH
                    }
                )
            }
        }

        // Optional subtle day label only when user explicitly filtered a single day
        val filterLabel = when {
            period == HistoryPeriod.WEEK && selectedWeekDay != null ->
                selectedWeekDay!!.formatLongFr().replaceFirstChar { it.uppercaseChar() }
            period == HistoryPeriod.MONTH && hasSelectedMonthDay ->
                selectedDate.formatLongFr().replaceFirstChar { it.uppercaseChar() }
            else -> null
        }
        if (filterLabel != null) {
            item(key = "day_filter_label") {
                Text(
                    text = filterLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        // Latest doses rounded white card
        item(key = "recent_doses_card") {
            MonochromeCard(cornerRadius = 28.dp) {
                if (displayedDoses.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Aucune prise récente",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Vos prises confirmées, ignorées ou manquées apparaîtront ici.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        displayedDoses.forEachIndexed { idx, dose ->
                            HistoryDoseRow(
                                dose = dose,
                                todayDate = todayDate,
                                showDivider = idx < displayedDoses.lastIndex,
                                onClick = { onToggleDoseTaken(dose) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekDotsCard(
    weekDates: List<AppDate>,
    todayDate: AppDate,
    weekByIso: Map<String, List<ScheduledDoseUi>>,
    selectedDay: AppDate?,
    missedColor: Color,
    onToggleDay: (AppDate) -> Unit
) {
    MonochromeCard(cornerRadius = 28.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            weekDates.forEachIndexed { index, date ->
                val doses = weekByIso[date.toIso()].orEmpty()
                val takenCount = doses.count { it.status == IntakeStatus.TAKEN }
                val missedCount = doses.count { it.status == IntakeStatus.MISSED }
                val isUpcoming = date > todayDate
                val isSelected = selectedDay == date

                val dotColor = when {
                    missedCount > 0 -> missedColor
                    !isUpcoming && takenCount > 0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val initial = AppDate.FRENCH_DAYS_INITIAL[index]

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onToggleDay(date) }
                        .padding(vertical = 4.dp)
                        .testTag("history_week_day_${date.toIso()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        width = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = CircleShape
                                    ).padding(3.dp)
                                } else {
                                    Modifier
                                }
                            )
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthDotsCard(
    monthAnchor: AppDate,
    todayDate: AppDate,
    selectedDate: AppDate?,
    adherenceMap: Map<String, DayAdherenceSummary>,
    missedColor: Color,
    onChangeMonth: (Int) -> Unit,
    onSelectDate: (AppDate) -> Unit
) {
    val firstDay = monthAnchor.firstOfMonth()
    val leadingEmpty = firstDay.dayOfWeekIso() - 1
    val daysInMonth = firstDay.daysInMonth()
    val rows = (leadingEmpty + daysInMonth + 6) / 7

    MonochromeCard(cornerRadius = 28.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onChangeMonth(-1) },
                    modifier = Modifier.testTag("history_prev_month")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Mois précédent",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = monthAnchor.formatMonthYearFr(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = { onChangeMonth(1) },
                    modifier = Modifier.testTag("history_next_month")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Mois suivant",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                AppDate.FRENCH_DAYS_INITIAL.forEach { initial ->
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (rowIndex in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0..6) {
                            val dayNumber = rowIndex * 7 + col - leadingEmpty + 1
                            if (dayNumber !in 1..daysInMonth) {
                                Spacer(modifier = Modifier.weight(1f))
                            } else {
                                val date = AppDate(firstDay.year, firstDay.month, dayNumber)
                                val summary = adherenceMap[date.toIso()]
                                val isUpcoming = date > todayDate
                                val isSelected = selectedDate == date
                                val isMissed = (summary?.missedCount ?: 0) > 0
                                val isTaken = !isUpcoming && !isMissed && (summary?.takenCount ?: 0) > 0

                                val dotColor = when {
                                    isMissed -> missedColor
                                    isTaken -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                                val labelColor = when {
                                    isMissed -> Color.White
                                    isTaken -> MaterialTheme.colorScheme.onPrimary
                                    isUpcoming -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.onSurface
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .clickable { onSelectDate(date) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .then(
                                                if (isSelected) {
                                                    Modifier.border(
                                                        width = 2.dp,
                                                        color = MaterialTheme.colorScheme.onBackground,
                                                        shape = CircleShape
                                                    ).padding(2.dp)
                                                } else Modifier
                                            )
                                            .clip(CircleShape)
                                            .background(dotColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNumber.toString(),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected || isTaken || isMissed) FontWeight.SemiBold
                                                else FontWeight.Normal,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = labelColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearDotsCard(
    year: Int,
    todayDate: AppDate,
    summaries: List<MonthAdherenceSummary>,
    missedColor: Color,
    onChangeYear: (Int) -> Unit,
    onSelectMonth: (Int) -> Unit
) {
    val byMonth = remember(summaries) { summaries.associateBy { it.month } }

    MonochromeCard(cornerRadius = 28.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onChangeYear(-1) },
                    modifier = Modifier.testTag("history_prev_year")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Année précédente",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = year.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = { onChangeYear(1) },
                    modifier = Modifier.testTag("history_next_year")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Année suivante",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in 0..2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (col in 0..3) {
                            val month = row * 4 + col + 1
                            val summary = byMonth[month]
                            val isFuture = year > todayDate.year || (year == todayDate.year && month > todayDate.month)
                            val isMissed = !isFuture && (summary?.missedCount ?: 0) > 0
                            val isTaken = !isFuture && !isMissed && (summary?.takenCount ?: 0) > 0

                            val dotColor = when {
                                isMissed -> missedColor
                                isTaken -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            val textColor = when {
                                isMissed -> Color.White
                                isTaken -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val pctText = if (isFuture || summary?.percentage == null) "—" else "${summary.percentage}%"

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectMonth(month) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = pctText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = textColor,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = FRENCH_MONTHS_SHORT_CAP[month - 1],
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryDoseRow(
    dose: ScheduledDoseUi,
    todayDate: AppDate,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val icon = when (dose.status) {
        IntakeStatus.TAKEN -> Icons.Outlined.Check
        IntakeStatus.MISSED, IntakeStatus.SKIPPED -> Icons.Outlined.Close
        IntakeStatus.PENDING -> Icons.Outlined.Schedule
    }
    val subtitle = formatHistoryDoseSubtitle(dose, todayDate)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("history_dose_row_${dose.uniqueKey}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MedicationPhotoCircle(
                photoPath = dose.medication.photoPath,
                fallbackIcon = icon,
                contentDescription = dose.status.labelFr,
                size = 48.dp,
                iconSize = 22.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = dose.medication.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
    }
}

private fun formatHistoryDoseSubtitle(dose: ScheduledDoseUi, todayDate: AppDate): String {
    val date = AppDate.fromIso(dose.dateIso)
    val daysDiff = date.daysUntil(todayDate)
    val dayPart = when (daysDiff) {
        0L -> "Aujourd'hui"
        1L -> "Hier"
        in 2L..6L -> AppDate.FRENCH_DAYS_FULL[date.dayOfWeekIso() - 1].replaceFirstChar { it.uppercaseChar() }
        else -> date.formatShortFr().replaceFirstChar { it.uppercaseChar() }
    }
    val statusPart = when (dose.status) {
        IntakeStatus.TAKEN -> "pris"
        IntakeStatus.MISSED -> "manquée"
        IntakeStatus.SKIPPED -> "ignorée"
        IntakeStatus.PENDING -> "prévue"
    }
    return "$dayPart, ${dose.timeFormatted}, $statusPart"
}
