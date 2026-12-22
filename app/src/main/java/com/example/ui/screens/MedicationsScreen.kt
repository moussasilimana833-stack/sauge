package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.MedicationEntity
import com.example.data.model.AppDate
import com.example.data.model.AppTime
import com.example.data.model.FrequencyType
import com.example.data.model.MedicationWithSchedules
import com.example.ui.components.CalmEmptyState
import com.example.ui.components.MonochromeCard
import com.example.ui.theme.LocalSaugeColors
import com.example.util.MedicationPhotoCircle

enum class MedicationFilter(val labelFr: String) {
    ALL("Tous"),
    ACTIVE("En cours"),
    FINISHED("Terminés")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationsScreen(
    medications: List<MedicationWithSchedules>,
    initialFilter: MedicationFilter = MedicationFilter.ALL,
    onAddClick: () -> Unit,
    onEditClick: (MedicationWithSchedules) -> Unit,
    onToggleActive: (MedicationWithSchedules, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { AppDate.today() }
    val nowTime = remember { AppTime.now() }
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember(initialFilter) { mutableStateOf(initialFilter) }
    var actionTarget by remember { mutableStateOf<MedicationWithSchedules?>(null) }
    var pendingDelete by remember { mutableStateOf<MedicationWithSchedules?>(null) }

    val activeCount = remember(medications, today) {
        medications.count { it.medication.isActive && !it.medication.isFinished(today) }
    }

    val displayed = remember(medications, searchQuery, filter, today) {
        medications
            .filter { item ->
                val isFinishedOrPaused = !item.medication.isActive || item.medication.isFinished(today)
                val matchesFilter = when (filter) {
                    MedicationFilter.ALL -> true
                    MedicationFilter.ACTIVE -> !isFinishedOrPaused
                    MedicationFilter.FINISHED -> isFinishedOrPaused
                }
                val q = searchQuery.trim().lowercase()
                val matchesQuery = q.isEmpty() ||
                    item.medication.name.lowercase().contains(q) ||
                    item.medication.dosage.lowercase().contains(q) ||
                    item.medication.form.labelFr.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
            .sortedBy { it.medication.name.lowercase() }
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
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header: extra-bold title + single soft-sage + circle button on right (exact match to image)
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Médicaments",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 36.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.0).sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                            .clickable(role = Role.Button, onClick = onAddClick)
                            .testTag("fab_add_medication"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Ajouter un médicament",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                }
                Text(
                    text = when {
                        medications.isEmpty() -> "Aucun traitement en cours"
                        activeCount == 1 -> "1 traitement en cours"
                        else -> "$activeCount traitements en cours"
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (medications.isEmpty()) {
            item(key = "empty") {
                CalmEmptyState(
                    icon = Icons.Outlined.Medication,
                    title = "Ajoutez votre premier médicament",
                    subtitle = "Suivez vos comprimés, sirops, gouttes ou injections sans effort, 100 % hors ligne.",
                    actionLabel = "Ajouter un médicament",
                    actionTestTag = "meds_empty_add_button",
                    onAction = onAddClick
                )
            }
        } else {
            // Pill search field (no leading magnifying glass, matching reference screenshot)
            item(key = "search") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 22.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Rechercher un médicament",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("meds_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Effacer la recherche",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Segmented control: Tous / En cours / Terminés
            item(key = "filter") {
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
                        MedicationFilter.entries.forEach { option ->
                            val selected = filter == option
                            val bg by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                animationSpec = tween(180),
                                label = "med_filter_bg"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(50))
                                    .background(bg)
                                    .clickable { filter = option }
                                    .testTag("meds_filter_${option.labelFr}"),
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

            if (displayed.isEmpty()) {
                item(key = "empty_filtered") {
                    CalmEmptyState(
                        icon = Icons.Outlined.Medication,
                        title = "Aucun résultat",
                        subtitle = "Essayez un autre filtre ou une autre recherche."
                    )
                }
            } else {
                item(key = "meds_card_list") {
                    MonochromeCard(cornerRadius = 28.dp) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            displayed.forEachIndexed { idx, item ->
                                val med = item.medication
                                val isFinished = med.isFinished(today)
                                val dimmed = !med.isActive || isFinished
                                val nextTime = nextScheduledTimeLabel(item, nowTime, isFinished)
                                val frequencyText = formatFrequencyReadableFr(med)

                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { actionTarget = item }
                                            .padding(horizontal = 18.dp, vertical = 14.dp)
                                            .testTag("med_card_${med.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        MedInitialsCircle(
                                            name = med.name,
                                            photoPath = med.photoPath,
                                            dimmed = dimmed
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = med.name,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant
                                                else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = frequencyText,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 15.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = nextTime,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                    if (idx < displayed.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.8.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            modifier = Modifier.padding(horizontal = 18.dp)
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

    // Item actions bottom sheet
    actionTarget?.let { item ->
        val med = item.medication
        val isFinished = med.isFinished(today)
        ModalBottomSheet(
            onDismissRequest = { actionTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    MedInitialsCircle(
                        name = med.name,
                        photoPath = med.photoPath,
                        dimmed = !med.isActive || isFinished
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(med.name, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "${formatFrequencyReadableFr(med)} · ${item.sortedTimes.joinToString(", ") { it.formatFr() }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)
                ActionSheetRow(Icons.Outlined.Edit, "Modifier le traitement") {
                    actionTarget = null
                    onEditClick(item)
                }
                if (!isFinished) {
                    ActionSheetRow(
                        icon = if (med.isActive) Icons.Outlined.PauseCircle else Icons.Outlined.PlayCircle,
                        label = if (med.isActive) "Mettre en pause" else "Reprendre les rappels"
                    ) {
                        onToggleActive(item, !med.isActive)
                        actionTarget = null
                    }
                }
                ActionSheetRow(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Supprimer",
                    isDestructive = true
                ) {
                    actionTarget = null
                    pendingDelete = item
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Supprimer ${target.medication.name} ?",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = "Les rappels associés et son historique local seront définitivement supprimés.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(target.medication.id)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_medication")
                ) {
                    Text(
                        text = "Supprimer",
                        color = LocalSaugeColors.current.missed
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Annuler", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }
}

@Composable
private fun MedInitialsCircle(
    name: String,
    photoPath: String? = null,
    dimmed: Boolean
) {
    if (!photoPath.isNullOrBlank()) {
        MedicationPhotoCircle(
            photoPath = photoPath,
            fallbackIcon = Icons.Outlined.Medication,
            contentDescription = name,
            size = 48.dp,
            iconSize = 22.dp
        )
        return
    }
    val initials = formatMedicationInitials(name)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * Matches the reference casing:
 * - Single word: first 2 letters, Title case ("Fer" -> "Fe", "Magnésium" -> "Ma")
 * - Multi-word: first letter of first 2 words, uppercase ("Vitamine D" -> "VD")
 */
private fun formatMedicationInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "M"
        words.size == 1 -> {
            val w = words[0]
            if (w.length == 1) w.uppercase()
            else "${w[0].uppercaseChar()}${w[1].lowercaseChar()}"
        }
        else -> "${words[0][0].uppercaseChar()}${words[1][0].uppercaseChar()}"
    }
}

private fun formatFrequencyReadableFr(med: MedicationEntity): String {
    return when (med.frequencyType) {
        FrequencyType.DAILY -> "Tous les jours"
        FrequencyType.INTERVAL_DAYS -> {
            if (med.intervalDays <= 1) "Tous les jours" else "Tous les ${med.intervalDays} jours"
        }
        FrequencyType.WEEKLY_DAYS -> {
            val days = med.parsedDaysOfWeek().sorted()
            when (days.size) {
                0 -> "Aucun jour"
                7 -> "Tous les jours"
                1 -> AppDate.FRENCH_DAYS_FULL[days[0] - 1].replaceFirstChar { it.uppercaseChar() }
                2 -> {
                    val d1 = AppDate.FRENCH_DAYS_FULL[days[0] - 1].replaceFirstChar { it.uppercaseChar() }
                    val d2 = AppDate.FRENCH_DAYS_FULL[days[1] - 1]
                    "$d1 et $d2"
                }
                else -> days.joinToString(", ") { AppDate.FRENCH_DAYS_SHORT[it - 1] }
            }
        }
    }
}

private fun nextScheduledTimeLabel(
    item: MedicationWithSchedules,
    now: AppTime,
    isFinished: Boolean
): String {
    if (isFinished) return "Fin"
    if (!item.medication.isActive) return "Pause"
    val times = item.sortedTimes
    if (times.isEmpty()) return "—"
    val upcoming = times.firstOrNull { it >= now }
    return (upcoming ?: times.first()).formatFr()
}

@Composable
private fun ActionSheetRow(
    icon: ImageVector,
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (isDestructive) LocalSaugeColors.current.missed else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}
