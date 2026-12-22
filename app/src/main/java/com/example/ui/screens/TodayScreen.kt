package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppDate
import com.example.data.model.AppTime
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationWithSchedules
import com.example.data.model.ReliabilityStatus
import com.example.data.model.ScheduledDoseUi
import com.example.data.model.formatTimeMillisFr
import com.example.ui.components.AlertDot
import com.example.ui.components.MonochromeCard
import com.example.ui.components.ReliabilityBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.HeroNumberStyle
import com.example.ui.theme.LocalSaugeColors
import com.example.util.ListenPillButton
import com.example.util.MedicationPhotoCircle
import com.example.util.rememberSpeechReader
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    todayDate: AppDate,
    doses: List<ScheduledDoseUi>,
    last7DaysDoses: List<ScheduledDoseUi>,
    medications: List<MedicationWithSchedules>,
    nextUpcomingDoseLabel: String?,
    snoozeMinutes: Int,
    reliability: ReliabilityStatus,
    onToggleTaken: (ScheduledDoseUi) -> Unit,
    onSetStatus: (ScheduledDoseUi, IntakeStatus) -> Unit,
    onRequestSkip: (ScheduledDoseUi) -> Unit = { onSetStatus(it, IntakeStatus.SKIPPED) },
    onSnooze: (ScheduledDoseUi) -> Unit,
    onAddMedicationClick: () -> Unit,
    onNavigateMedications: (String?) -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateSettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarms: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    var selectedDose by remember { mutableStateOf<ScheduledDoseUi?>(null) }
    val speechReader = rememberSpeechReader()

    // Stop reading aloud whenever user swipes to another page
    LaunchedEffect(pagerState.currentPage) {
        speechReader.stop()
    }

    // Live minute ticker so unmarked doses switch to "oublié / en retard" right after their scheduled minute
    var currentMinutes by remember { mutableIntStateOf(AppTime.now().minutesOfDay()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentMinutes = AppTime.now().minutesOfDay()
            delay(20_000L)
        }
    }

    val sortedDoses = remember(doses) {
        doses.sortedWith(compareBy<ScheduledDoseUi> { it.minutesOfDay }.thenBy { it.medication.name.lowercase() })
    }

    val isOverdueNow: (ScheduledDoseUi) -> Boolean = { dose ->
        dose.status == IntakeStatus.MISSED ||
            (dose.status == IntakeStatus.PENDING && currentMinutes > dose.minutesOfDay)
    }

    val overdueDoses = sortedDoses.filter(isOverdueNow)
    val pendingUpcomingDoses = sortedDoses.filter {
        it.status == IntakeStatus.PENDING && currentMinutes <= it.minutesOfDay
    }
    val closestPendingTime = pendingUpcomingDoses.firstOrNull()?.minutesOfDay

    // Group every undone dose sharing the highest-priority time (overdue first, then closest upcoming)
    val focusTimeMinutes = overdueDoses.firstOrNull()?.minutesOfDay ?: closestPendingTime
    val focusGroup = if (focusTimeMinutes != null) {
        sortedDoses.filter {
            it.minutesOfDay == focusTimeMinutes && (it.status == IntakeStatus.PENDING || it.status == IntakeStatus.MISSED)
        }
    } else {
        emptyList()
    }
    val focusIsOverdue = focusGroup.any(isOverdueNow)
    val allDoneToday = sortedDoses.isNotEmpty() && focusGroup.isEmpty()

    fun displayStateOf(dose: ScheduledDoseUi): DisplayDoseState = when {
        dose.status == IntakeStatus.TAKEN -> DisplayDoseState.TAKEN
        dose.status == IntakeStatus.SKIPPED -> DisplayDoseState.SKIPPED
        isOverdueNow(dose) -> DisplayDoseState.OVERDUE
        closestPendingTime != null && dose.minutesOfDay == closestPendingTime -> DisplayDoseState.TO_TAKE
        else -> DisplayDoseState.UPCOMING
    }

    val activeMeds = remember(medications, todayDate) {
        medications.filter { it.medication.isActive && !it.medication.isFinished(todayDate) }
    }

    val handleSpeak: (String) -> Unit = { text ->
        if (speechReader.isSpeaking) speechReader.stop() else speechReader.speak(text)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 4 equal circular pagination dots centered right below the status bar
        Row(
            modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(4) { index ->
                val selected = pagerState.currentPage == index
                val dotColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                    animationSpec = tween(180),
                    label = "home_dot_color"
                )
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .testTag("home_dot_$index")
                )
            }
        }

        // Only appears if notification or exact alarm permission is actually missing
        if (!reliability.notificationsGranted ||
            (reliability.needsExactAlarmPermissionApi && !reliability.exactAlarmsGranted)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                ReliabilityBanner(
                    status = reliability,
                    onRequestNotifications = onRequestNotifications,
                    onOpenExactAlarms = onOpenExactAlarms
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                when (page) {
                    0 -> MaintenantPage(
                        allDoses = sortedDoses,
                        focusGroup = focusGroup,
                        focusIsOverdue = focusIsOverdue,
                        allDoneToday = allDoneToday,
                        nextUpcomingDoseLabel = nextUpcomingDoseLabel,
                        displayStateOf = ::displayStateOf,
                        isSpeaking = speechReader.isSpeaking,
                        onSpeak = handleSpeak,
                        onMarkTaken = { dose -> onSetStatus(dose, IntakeStatus.TAKEN) },
                        onSnooze = onSnooze,
                        onSkip = onRequestSkip,
                        onDoseClick = { dose -> selectedDose = dose },
                        onAddMedicationClick = onAddMedicationClick
                    )

                    1 -> TodayRemainingPage(
                        doses = sortedDoses,
                        nextUpcomingDoseLabel = nextUpcomingDoseLabel,
                        displayStateOf = ::displayStateOf,
                        isSpeaking = speechReader.isSpeaking,
                        onSpeak = handleSpeak,
                        onDoseClick = { dose -> selectedDose = dose },
                        onAddMedicationClick = onAddMedicationClick
                    )

                    2 -> MyTreatmentsPage(
                        todayDate = todayDate,
                        activeMeds = activeMeds,
                        isSpeaking = speechReader.isSpeaking,
                        onSpeak = handleSpeak,
                        onOpenMedications = { onNavigateMedications("ACTIVE") },
                        onAddMedicationClick = onAddMedicationClick
                    )

                    else -> LastSevenDaysPage(
                        todayDate = todayDate,
                        last7DaysDoses = last7DaysDoses,
                        isSpeaking = speechReader.isSpeaking,
                        onSpeak = handleSpeak,
                        onNavigateHistory = onNavigateHistory
                    )
                }
            }
        }
    }

    // Individual dose action sheet with photo & large readable options
    selectedDose?.let { dose ->
        ModalBottomSheet(
            onDismissRequest = { selectedDose = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MedicationPhotoCircle(
                        photoPath = dose.medication.photoPath,
                        fallbackIcon = Icons.Outlined.Medication,
                        contentDescription = dose.medication.name,
                        size = 54.dp,
                        iconSize = 26.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dose.medication.name,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = momentIconForTime(dose.scheduleTime),
                                contentDescription = momentLabelForTime(dose.scheduleTime),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${momentLabelForTime(dose.scheduleTime)}, ${dose.timeFormatted} · ${formatDoseDetails(dose)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(status = dose.status)
                }
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)
                SheetMenuRow(Icons.Outlined.CheckCircle, "J'ai pris ce médicament") {
                    onSetStatus(dose, IntakeStatus.TAKEN)
                    selectedDose = null
                }
                SheetMenuRow(Icons.Outlined.Schedule, "Rappeler plus tard ($snoozeMinutes min)") {
                    onSnooze(dose)
                    selectedDose = null
                }
                SheetMenuRow(Icons.Outlined.Close, "Ignorer cette fois") {
                    onRequestSkip(dose)
                    selectedDose = null
                }
                if (dose.status != IntakeStatus.PENDING) {
                    SheetMenuRow(Icons.Outlined.History, "Remettre à prendre") {
                        onSetStatus(dose, IntakeStatus.PENDING)
                        selectedDose = null
                    }
                }
            }
        }
    }
}

/**
 * Interface 1 — Maintenant: accessible giant time, photo + name + dose + sun/moon icon,
 * big green "J'ai pris" button, Reporter/Ignorer pills, offline "Écouter", and full today's list.
 */
@Composable
private fun MaintenantPage(
    allDoses: List<ScheduledDoseUi>,
    focusGroup: List<ScheduledDoseUi>,
    focusIsOverdue: Boolean,
    allDoneToday: Boolean,
    nextUpcomingDoseLabel: String?,
    displayStateOf: (ScheduledDoseUi) -> DisplayDoseState,
    isSpeaking: Boolean,
    onSpeak: (String) -> Unit,
    onMarkTaken: (ScheduledDoseUi) -> Unit,
    onSnooze: (ScheduledDoseUi) -> Unit,
    onSkip: (ScheduledDoseUi) -> Unit,
    onDoseClick: (ScheduledDoseUi) -> Unit,
    onAddMedicationClick: () -> Unit
) {
    val sauge = LocalSaugeColors.current
    val primary = MaterialTheme.colorScheme.primary
    val singleFocus = focusGroup.singleOrNull()
    val hasMultipleAtSameTime = focusGroup.size > 1

    val headerLabel = when {
        focusIsOverdue -> "En retard"
        allDoneToday -> "Aujourd'hui"
        else -> "Maintenant"
    }

    val speechText = remember(focusGroup, focusIsOverdue, allDoneToday, nextUpcomingDoseLabel) {
        when {
            allDoneToday -> {
                val next = nextUpcomingDoseLabel?.let { " Prochaine prise : $it." } ?: ""
                "Bravo, vous avez tout pris aujourd'hui.$next"
            }
            singleFocus != null -> {
                val moment = momentLabelForTime(singleFocus.scheduleTime)
                val timeSpoken = spokenTimeFr(singleFocus.scheduleTime)
                val prefix = if (focusIsOverdue) "En retard. " else "Prochaine prise. "
                "$prefix${singleFocus.medication.name}, ${formatDoseDetails(singleFocus)}. $moment, à $timeSpoken."
            }
            hasMultipleAtSameTime -> {
                val first = focusGroup.first()
                val names = focusGroup.joinToString(", ") { it.medication.name }
                val prefix = if (focusIsOverdue) "En retard. " else ""
                "$prefix${focusGroup.size} médicaments à ${spokenTimeFr(first.scheduleTime)} : $names."
            }
            else -> "Aucun médicament prévu aujourd'hui."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 20.dp)
            .padding(top = 22.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Short label with icon + color + word
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (focusIsOverdue) {
                AlertDot(size = 8.dp)
            } else if (focusGroup.isNotEmpty()) {
                Icon(
                    imageVector = momentIconForTime(focusGroup.first().scheduleTime),
                    contentDescription = momentLabelForTime(focusGroup.first().scheduleTime),
                    tint = primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = if (focusGroup.isNotEmpty() && !focusIsOverdue) {
                    "$headerLabel · ${momentLabelForTime(focusGroup.first().scheduleTime)}"
                } else headerLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = if (focusIsOverdue) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (focusIsOverdue) sauge.missed else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (allDoneToday) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 10.dp)
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Tout pris",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Text(
                text = "Bravo, vous avez tout pris",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("home_all_done_title")
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = nextUpcomingDoseLabel?.let { "Prochaine prise : $it" }
                    ?: "Aucune autre prise prévue",
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        } else {
            Text(
                text = focusGroup.firstOrNull()?.timeFormatted ?: "—:—",
                style = HeroNumberStyle,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.testTag("home_hero_time")
            )
        }

        // Single focused medication: photo + name + dose + big green "J'ai pris" button
        if (singleFocus != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                MedicationPhotoCircle(
                    photoPath = singleFocus.medication.photoPath,
                    fallbackIcon = Icons.Outlined.Medication,
                    contentDescription = singleFocus.medication.name,
                    size = 62.dp,
                    iconSize = 28.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = singleFocus.medication.name,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatDoseDetails(singleFocus),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Big unmistakable primary green "J'ai pris" button
            Button(
                onClick = { onMarkTaken(singleFocus) },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .testTag("home_action_taken")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.size(10.dp))
                Text(
                    text = "J'ai pris",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Secondary actions: Reporter & Ignorer side by side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SecondaryActionPill(
                    icon = Icons.Outlined.Schedule,
                    label = "Reporter",
                    testTag = "home_action_snooze",
                    onClick = { onSnooze(singleFocus) },
                    modifier = Modifier.weight(1f)
                )
                SecondaryActionPill(
                    icon = Icons.Outlined.Close,
                    label = "Ignorer",
                    testTag = "home_action_skip",
                    onClick = { onSkip(singleFocus) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else if (hasMultipleAtSameTime) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${focusGroup.size} médicaments à cette heure",
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))

            MonochromeCard(cornerRadius = 28.dp) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    focusGroup.forEachIndexed { idx, dose ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDoseClick(dose) }
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .testTag("home_group_dose_${dose.uniqueKey}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MedicationPhotoCircle(
                                photoPath = dose.medication.photoPath,
                                fallbackIcon = if (focusIsOverdue) Icons.Outlined.ErrorOutline else Icons.Outlined.Medication,
                                contentDescription = dose.medication.name,
                                containerColor = if (focusIsOverdue) sauge.missedContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                iconTint = if (focusIsOverdue) sauge.missed else primary,
                                size = 50.dp,
                                iconSize = 24.dp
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
                                    text = formatDoseDetails(dose),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable(role = Role.Button) { onMarkTaken(dose) }
                                    .testTag("home_group_taken_${dose.uniqueKey}"),
                                shape = RoundedCornerShape(50),
                                color = primary,
                                tonalElevation = 0.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "J'ai pris ${dose.medication.name}",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "J'ai pris",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                        if (idx < focusGroup.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                        }
                    }
                }
            }
        } else if (!allDoneToday) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = nextUpcomingDoseLabel?.let { "Prochaine prise : $it" }
                    ?: "Aucun médicament prévu aujourd'hui",
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        ListenPillButton(
            isSpeaking = isSpeaking,
            onClick = { onSpeak(speechText) },
            testTag = "home_maintenant_listen_button"
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Full scrollable list of today's doses with photo, sun/moon icon, color + word state
        MonochromeCard(cornerRadius = 28.dp) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                if (allDoses.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onAddMedicationClick)
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Ajoutez votre premier médicament",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    allDoses.forEachIndexed { idx, dose ->
                        val state = displayStateOf(dose)
                        val moment = momentLabelForTime(dose.scheduleTime)
                        val isMissed = state == DisplayDoseState.OVERDUE
                        val isNow = state == DisplayDoseState.TO_TAKE
                        val statusLine = when (state) {
                            DisplayDoseState.TAKEN -> {
                                val realTime = dose.actionTimestamp?.let(::formatTimeMillisFr) ?: dose.timeFormatted
                                "$moment, $realTime : déjà pris"
                            }
                            else -> "$moment, ${dose.timeFormatted} : ${state.labelFr}"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDoseClick(dose) }
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            MedicationPhotoCircle(
                                photoPath = dose.medication.photoPath,
                                fallbackIcon = when (state) {
                                    DisplayDoseState.TAKEN -> Icons.Outlined.Check
                                    DisplayDoseState.SKIPPED -> Icons.Outlined.Close
                                    DisplayDoseState.OVERDUE -> Icons.Outlined.Close
                                    DisplayDoseState.TO_TAKE, DisplayDoseState.UPCOMING -> Icons.Outlined.Medication
                                },
                                contentDescription = dose.medication.name,
                                containerColor = when {
                                    isMissed -> sauge.missedContainer
                                    isNow -> primary
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                iconTint = when {
                                    isMissed -> sauge.missed
                                    isNow -> MaterialTheme.colorScheme.onPrimary
                                    else -> primary
                                },
                                size = 50.dp,
                                iconSize = 23.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = dose.medication.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = momentIconForTime(dose.scheduleTime),
                                        contentDescription = moment,
                                        tint = when {
                                            isMissed -> sauge.missed
                                            isNow -> primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = statusLine,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 15.sp,
                                            fontWeight = if (isMissed || isNow) FontWeight.Medium else FontWeight.Normal
                                        ),
                                        color = when {
                                            isMissed -> sauge.missed
                                            isNow -> primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (idx < allDoses.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryActionPill(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatDoseDetails(dose: ScheduledDoseUi): String {
    val qty = dose.medication.form.formatQuantity(dose.medication.quantity)
    return buildString {
        append(qty)
        if (dose.medication.dosage.isNotBlank()) {
            append(" · ")
            append(dose.medication.dosage)
        }
        if (dose.medication.mealInstruction.labelFr != "Aucune consigne") {
            append(", ")
            append(dose.medication.mealInstruction.labelFr.lowercase())
        }
    }
}

@Composable
private fun SheetMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
