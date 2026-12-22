package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.data.model.ScheduledDoseUi
import com.example.data.model.formatTimeMillisFr
import com.example.ui.components.MonochromeCard
import com.example.ui.theme.LocalSaugeColors
import com.example.util.ListenPillButton
import com.example.util.MedicationPhotoCircle

internal enum class DisplayDoseState(val labelFr: String) {
    TAKEN("déjà pris"),
    TO_TAKE("à prendre"),
    UPCOMING("plus tard"),
    OVERDUE("oublié"),
    SKIPPED("ignoré")
}

internal fun momentLabelForTime(timeString: String): String {
    val hour = AppTime.fromString(timeString).hour
    return when {
        hour < 12 -> "Matin"
        hour < 18 -> "Après-midi"
        else -> "Soir"
    }
}

internal fun momentIconForTime(timeString: String): ImageVector {
    val hour = AppTime.fromString(timeString).hour
    return if (hour < 18) Icons.Outlined.WbSunny else Icons.Outlined.NightsStay
}

internal fun spokenTimeFr(timeString: String): String {
    val t = AppTime.fromString(timeString)
    return if (t.minute == 0) "${t.hour} heures" else "${t.hour} heures ${t.minute}"
}

/**
 * Interface 2 — Aujourd'hui (exact match to Prises_du_jour_2x_fcce459a.png).
 * Zero fractions, zero percentages: large remaining count, one round badge per dose,
 * clear photo + sun/moon + status words, and offline "Écouter" button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayRemainingPage(
    doses: List<ScheduledDoseUi>,
    nextUpcomingDoseLabel: String?,
    displayStateOf: (ScheduledDoseUi) -> DisplayDoseState,
    isSpeaking: Boolean,
    onSpeak: (String) -> Unit,
    onDoseClick: (ScheduledDoseUi) -> Unit,
    onAddMedicationClick: () -> Unit
) {
    val sauge = LocalSaugeColors.current
    val primary = MaterialTheme.colorScheme.primary
    val remaining = doses.count {
        it.status == IntakeStatus.PENDING || it.status == IntakeStatus.MISSED
    }
    val allTaken = doses.isNotEmpty() && remaining == 0

    val speechText = remember(doses, remaining, allTaken, nextUpcomingDoseLabel) {
        when {
            doses.isEmpty() -> "Aucun médicament prévu aujourd'hui."
            allTaken -> {
                val next = nextUpcomingDoseLabel?.let { " Prochaine prise : $it." } ?: ""
                "Bravo, vous avez tout pris aujourd'hui.$next"
            }
            else -> {
                val word = if (remaining == 1) "médicament à prendre" else "médicaments à prendre"
                val todoNames = doses
                    .filter { it.status == IntakeStatus.PENDING || it.status == IntakeStatus.MISSED }
                    .joinToString(", ") { "${it.medication.name} à ${spokenTimeFr(it.scheduleTime)}" }
                "Aujourd'hui, il reste $remaining $word. $todoNames."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            doses.isEmpty() -> {
                Text(
                    text = "Aujourd'hui",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Aucun médicament prévu",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            allTaken -> {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Tout pris",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Bravo, vous avez tout pris",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("home_today_bravo")
                )
                nextUpcomingDoseLabel?.let { next ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Prochaine prise : $next",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            else -> {
                Text(
                    text = "Aujourd'hui, il reste",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = remaining.toString(),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 96.sp,
                        lineHeight = 104.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("home_remaining_count")
                )
                Text(
                    text = if (remaining == 1) "médicament à prendre" else "médicaments à prendre",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // One clear round badge per dose (solid green check / coral red cross / dashed green ring with pill)
        if (doses.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                doses.forEach { dose ->
                    val state = displayStateOf(dose)
                    val isDone = state == DisplayDoseState.TAKEN
                    val isMissed = state == DisplayDoseState.OVERDUE || state == DisplayDoseState.SKIPPED
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(58.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onDoseClick(dose) }
                            .testTag("home_today_circle_${dose.uniqueKey}"),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isDone -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "${dose.medication.name} déjà pris",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            isMissed -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(sauge.missed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "${dose.medication.name} ${state.labelFr}",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            else -> {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(
                                        color = primary,
                                        radius = (size.minDimension / 2f) - 2.dp.toPx(),
                                        style = Stroke(
                                            width = 2.5.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                        )
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Medication,
                                    contentDescription = "${dose.medication.name} ${state.labelFr}",
                                    tint = primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        // Rounded white card listing every dose with photo/icon + sun/moon + status words
        MonochromeCard(cornerRadius = 28.dp) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                if (doses.isEmpty()) {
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
                    doses.forEachIndexed { idx, dose ->
                        val state = displayStateOf(dose)
                        val moment = momentLabelForTime(dose.scheduleTime)
                        val isMissed = state == DisplayDoseState.OVERDUE
                        val statusText = when (state) {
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
                                    DisplayDoseState.OVERDUE, DisplayDoseState.SKIPPED -> Icons.Outlined.Close
                                    else -> Icons.Outlined.Medication
                                },
                                contentDescription = dose.medication.name,
                                containerColor = if (isMissed) sauge.missedContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                iconTint = if (isMissed) sauge.missed else primary,
                                size = 50.dp,
                                iconSize = 24.dp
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
                                        tint = if (isMissed) sauge.missed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                        color = if (isMissed) sauge.missed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (idx < doses.lastIndex) {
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

        Spacer(modifier = Modifier.height(18.dp))

        ListenPillButton(
            isSpeaking = isSpeaking,
            onClick = { onSpeak(speechText) },
            testTag = "home_today_listen_button"
        )
    }
}

/**
 * Interface 3 — Mes traitements (exact match to Mes_traitements_2x_f8dd1d2a.png).
 * Shows active treatment count, photo + name + "Encore X jours" + visual fill bar,
 * and tall full-width green "Ajouter un médicament" button + offline "Écouter".
 */
@Composable
internal fun MyTreatmentsPage(
    todayDate: AppDate,
    activeMeds: List<MedicationWithSchedules>,
    isSpeaking: Boolean,
    onSpeak: (String) -> Unit,
    onOpenMedications: () -> Unit,
    onAddMedicationClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val count = activeMeds.size

    val speechText = remember(activeMeds, todayDate) {
        if (activeMeds.isEmpty()) {
            "Vous ne suivez aucun médicament pour le moment. Appuyez sur Ajouter un médicament."
        } else {
            val head = if (count == 1) "Vous suivez 1 médicament en ce moment."
            else "Vous suivez $count médicaments en ce moment."
            val details = activeMeds.joinToString(". ") { item ->
                val rem = item.medication.remainingDays(todayDate)
                val dur = when {
                    rem == null -> "tous les jours"
                    rem == 0 -> "dernier jour"
                    rem == 1 -> "encore 1 jour"
                    else -> "encore $rem jours"
                }
                "${item.medication.name}, $dur"
            }
            "$head $details."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Vous suivez",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 96.sp,
                lineHeight = 104.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("home_treatments_count")
        )
        Text(
            text = if (count <= 1) "médicament en ce moment" else "médicaments en ce moment",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.Normal
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(26.dp))

        if (activeMeds.isNotEmpty()) {
            MonochromeCard(cornerRadius = 28.dp) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    activeMeds.forEachIndexed { idx, item ->
                        val med = item.medication
                        val remDays = med.remainingDays(todayDate)
                        val progress = med.treatmentProgress(todayDate)
                        val durationText = when {
                            remDays == null -> "Traitement continu"
                            remDays == 0 -> "Dernier jour"
                            remDays == 1 -> "Encore 1 jour"
                            else -> "Encore $remDays jours"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenMedications)
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            MedicationPhotoCircle(
                                photoPath = med.photoPath,
                                fallbackIcon = Icons.Outlined.Medication,
                                contentDescription = med.name,
                                size = 50.dp,
                                iconSize = 24.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = med.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = durationText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress ?: 1f)
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(primary.copy(alpha = if (progress != null) 1f else 0.55f))
                                    )
                                }
                            }
                        }
                        if (idx < activeMeds.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        Button(
            onClick = onAddMedicationClick,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .testTag("home_add_medication_primary")
        ) {
            Text(
                text = "Ajouter un médicament",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        ListenPillButton(
            isSpeaking = isSpeaking,
            onClick = { onSpeak(speechText) },
            testTag = "home_treatments_listen_button"
        )
    }
}

/**
 * Interface 4 — Les 7 derniers jours (exact match to Suivi_sur_7_jours_2x_e07c7c40.png).
 * Shows real missed count, 7 day icons ending with "Auj." (green check / red cross / clock),
 * clear legend card matching color + icon + word, and offline "Écouter" button.
 */
@Composable
internal fun LastSevenDaysPage(
    todayDate: AppDate,
    last7DaysDoses: List<ScheduledDoseUi>,
    isSpeaking: Boolean,
    onSpeak: (String) -> Unit,
    onNavigateHistory: () -> Unit
) {
    val sauge = LocalSaugeColors.current
    val primary = MaterialTheme.colorScheme.primary

    val days = remember(todayDate) { (-6..0).map { todayDate.addDays(it) } }
    val dosesByIso = remember(last7DaysDoses) { last7DaysDoses.groupBy { it.dateIso } }
    val missedTotal = remember(last7DaysDoses) {
        last7DaysDoses.count { it.status == IntakeStatus.MISSED }
    }

    val speechText = remember(missedTotal) {
        val countSentence = when (missedTotal) {
            0 -> "Ces 7 derniers jours, vous n'avez oublié aucun médicament. Bravo !"
            1 -> "Ces 7 derniers jours, vous avez oublié 1 médicament."
            else -> "Ces 7 derniers jours, vous avez oublié $missedTotal médicaments."
        }
        "$countSentence Vert veut dire que vous avez tout pris. Rouge veut dire que vous avez oublié. L'horloge veut dire que la journée n'est pas encore finie."
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Ces 7 derniers jours",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = missedTotal.toString(),
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 96.sp,
                lineHeight = 104.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("home_7days_missed_count")
        )
        Text(
            text = when (missedTotal) {
                0 -> "aucun oubli, bravo !"
                1 -> "médicament oublié"
                else -> "médicaments oubliés"
            },
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.Normal
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 7-day circle card ending with "Auj."
        MonochromeCard(cornerRadius = 28.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateHistory)
                    .padding(horizontal = 12.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                days.forEach { date ->
                    val isToday = date == todayDate
                    val dayDoses = dosesByIso[date.toIso()].orEmpty()
                    val hasMissed = dayDoses.any { it.status == IntakeStatus.MISSED }
                    val hasPending = dayDoses.any { it.status == IntakeStatus.PENDING }
                    val hasTaken = dayDoses.any { it.status == IntakeStatus.TAKEN }

                    val dayLabel = if (isToday) "Auj." else AppDate.FRENCH_DAYS_SHORT[date.dayOfWeekIso() - 1]
                    val (bg, icon, tint, desc) = when {
                        isToday && hasPending -> DayCircleStyle(
                            MaterialTheme.colorScheme.surfaceVariant,
                            Icons.Outlined.Schedule,
                            primary,
                            "Aujourd'hui, journée en cours"
                        )
                        hasMissed -> DayCircleStyle(
                            sauge.missed,
                            Icons.Outlined.Close,
                            Color.White,
                            "$dayLabel, oubli"
                        )
                        hasTaken -> DayCircleStyle(
                            primary,
                            Icons.Outlined.Check,
                            MaterialTheme.colorScheme.onPrimary,
                            "$dayLabel, tout pris"
                        )
                        isToday -> DayCircleStyle(
                            MaterialTheme.colorScheme.surfaceVariant,
                            Icons.Outlined.Schedule,
                            primary,
                            "Aujourd'hui, journée pas encore finie"
                        )
                        else -> DayCircleStyle(
                            MaterialTheme.colorScheme.surfaceVariant,
                            Icons.Outlined.Check,
                            primary.copy(alpha = 0.5f),
                            "$dayLabel, rien de prévu"
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = desc,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Legend card (exact match to mockup: Vert / Rouge / Horloge)
        MonochromeCard(cornerRadius = 28.dp) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                LegendRow(
                    circleBg = MaterialTheme.colorScheme.surfaceVariant,
                    icon = Icons.Outlined.Check,
                    iconTint = primary,
                    title = "Vert",
                    subtitle = "Vous avez tout pris",
                    showDivider = true
                )
                LegendRow(
                    circleBg = sauge.missedContainer,
                    icon = Icons.Outlined.Close,
                    iconTint = sauge.missed,
                    title = "Rouge",
                    subtitle = "Vous avez oublié",
                    showDivider = true
                )
                LegendRow(
                    circleBg = MaterialTheme.colorScheme.surfaceVariant,
                    icon = Icons.Outlined.Schedule,
                    iconTint = primary,
                    title = "Horloge",
                    subtitle = "Journée pas encore finie",
                    showDivider = false
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        ListenPillButton(
            isSpeaking = isSpeaking,
            onClick = { onSpeak(speechText) },
            testTag = "home_7days_listen_button"
        )
    }
}

private data class DayCircleStyle(
    val bg: Color,
    val icon: ImageVector,
    val tint: Color,
    val desc: String
)

@Composable
private fun LegendRow(
    circleBg: Color,
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    showDivider: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(circleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(23.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
