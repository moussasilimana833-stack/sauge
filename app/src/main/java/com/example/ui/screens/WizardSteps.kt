package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppDate
import com.example.data.model.AppTime
import com.example.data.model.DurationType
import com.example.data.model.FrequencyType
import com.example.data.model.MealInstruction
import com.example.data.model.MedicationForm
import com.example.ui.components.MonochromeCard
import com.example.ui.theme.LocalSaugeColors
import com.example.util.ListenPillButton
import com.example.util.MedicationPhotoCircle

internal enum class DayMoment(
    val labelFr: String,
    val defaultTime: AppTime,
    val icon: ImageVector
) {
    MORNING("Matin", AppTime(8, 0), Icons.Outlined.WbSunny),
    NOON("Midi", AppTime(12, 30), Icons.Outlined.WbSunny),
    EVENING("Soir", AppTime(19, 0), Icons.Outlined.NightsStay),
    NIGHT("Nuit", AppTime(22, 0), Icons.Outlined.Bedtime)
}

internal fun iconForForm(form: MedicationForm): ImageVector = when (form) {
    MedicationForm.TABLET -> Icons.Outlined.Medication
    MedicationForm.SYRUP -> Icons.Outlined.LocalDrink
    MedicationForm.DROPS -> Icons.Outlined.WaterDrop
    MedicationForm.INJECTION -> Icons.Outlined.Vaccines
}

@Composable
internal fun WizardErrorInline(message: String?) {
    val sauge = LocalSaugeColors.current
    AnimatedVisibility(visible = !message.isNullOrBlank()) {
        message?.let { text ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(sauge.missedContainer)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("wizard_inline_error"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = "Attention",
                    tint = sauge.missed,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = sauge.missed
                )
            }
        }
    }
}

/** Step 1: Quel médicament ? (Photo + nom au clavier ou voix) */
@Composable
internal fun StepNameAndPhoto(
    name: String,
    photoPath: String?,
    nameError: String?,
    onNameChange: (String) -> Unit,
    onPhotoClick: () -> Unit,
    onRemovePhoto: () -> Unit,
    onVoiceInputClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val sauge = LocalSaugeColors.current

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // Large button/card to photograph the medication box
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .clip(RoundedCornerShape(28.dp))
                .clickable(role = Role.Button, onClick = onPhotoClick)
                .testTag("wizard_photo_button"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.5.dp,
                color = if (photoPath != null) primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MedicationPhotoCircle(
                    photoPath = photoPath,
                    fallbackIcon = Icons.Outlined.AddAPhoto,
                    contentDescription = "Photo du médicament",
                    size = 64.dp,
                    iconSize = 28.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (photoPath == null) "Photographier la boîte" else "Changer la photo",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (photoPath == null) "Aide à ne pas se tromper" else "Photo bien enregistrée",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (photoPath != null) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onRemovePhoto)
                            .testTag("wizard_remove_photo_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Supprimer la photo",
                            tint = sauge.missed,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        // Name input + voice button
        Column {
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                label = {
                    Text(
                        text = "Nom du médicament",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
                    )
                },
                placeholder = {
                    Text(
                        text = "Ex. Fer, Vitamine D",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    cursorColor = primary
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wizard_name_input")
            )
            WizardErrorInline(nameError)
        }

        // Big voice dictation button
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClick = onVoiceInputClick)
                .testTag("wizard_voice_input_button"),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = "Dire le nom",
                    tint = primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.size(10.dp))
                Text(
                    text = "Dire le nom à voix haute",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

/** Step 2: Combien à chaque fois ? (Images forme + gros − / + + mg facultatif) */
@Composable
internal fun StepDoseAndForm(
    selectedForm: MedicationForm?,
    quantity: Int,
    dosageText: String,
    formError: String?,
    quantityError: String?,
    onSelectForm: (MedicationForm) -> Unit,
    onQuantityChange: (Int) -> Unit,
    onDosageChange: (String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val forms = MedicationForm.entries

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // 2x2 image cards for form
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (row in 0..1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (col in 0..1) {
                        val form = forms[row * 2 + col]
                        val isSelected = selectedForm == form
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(104.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(role = Role.RadioButton) { onSelectForm(form) }
                                .testTag("wizard_form_${form.name}"),
                            shape = RoundedCornerShape(24.dp),
                            color = if (isSelected) primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Icon(
                                    imageVector = iconForForm(form),
                                    contentDescription = form.labelFr,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = form.labelFr,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            WizardErrorInline(formError)
        }

        // Big - / + stepper
        Column {
            MonochromeCard(cornerRadius = 28.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BigCircleStepperButton(
                        icon = Icons.Outlined.Remove,
                        contentDescription = "Moins",
                        enabled = quantity > 0,
                        testTag = "wizard_qty_minus",
                        onClick = { onQuantityChange((quantity - 1).coerceAtLeast(0)) }
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (quantity > 0) quantity.toString() else "—",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (selectedForm != null && quantity > 0) {
                            Text(
                                text = selectedForm.defaultUnitFr,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    BigCircleStepperButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = "Plus",
                        enabled = quantity < 30,
                        testTag = "wizard_qty_plus",
                        onClick = { onQuantityChange((quantity + 1).coerceAtMost(30)) }
                    )
                }
            }
            WizardErrorInline(quantityError)
        }

        // Optional mg dosage
        OutlinedTextField(
            value = dosageText,
            onValueChange = onDosageChange,
            label = {
                Text(
                    text = "Dosage en mg (facultatif)",
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
                )
            },
            placeholder = {
                Text(
                    text = "Ex. 500 mg",
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
                )
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                fontSize = 19.sp,
                color = MaterialTheme.colorScheme.onSurface
            ),
            shape = RoundedCornerShape(20.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                cursorColor = primary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wizard_dosage_input")
        )
    }
}

/** Step 3: Quand le prendre ? (Matin, Midi, Soir, Nuit — plusieurs choix, heure modifiable) */
@Composable
internal fun StepMomentsAndTimes(
    selectedMoments: Map<DayMoment, AppTime>,
    error: String?,
    onToggleMoment: (DayMoment) -> Unit,
    onEditTime: (DayMoment, AppTime) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DayMoment.entries.forEach { moment ->
            val currentTime = selectedMoments[moment]
            val isSelected = currentTime != null

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 76.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.Checkbox) { onToggleMoment(moment) }
                    .testTag("wizard_moment_${moment.name}"),
                shape = RoundedCornerShape(24.dp),
                color = if (isSelected) primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = moment.icon,
                            contentDescription = moment.labelFr,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = moment.labelFr,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentTime != null) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button) { onEditTime(moment, currentTime) }
                                .testTag("wizard_moment_time_${moment.name}"),
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = currentTime.formatFr(),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = primary
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Changer l'heure",
                                    tint = primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        WizardErrorInline(error)
    }
}

/** Step 4: Avec le repas ? (Avant, Pendant, Après, Peu importe avec image claire) */
@Composable
internal fun StepMealTiming(
    selectedMeal: MealInstruction?,
    error: String?,
    onSelectMeal: (MealInstruction) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val options = listOf(
        MealInstruction.BEFORE_MEAL to "Avant",
        MealInstruction.WITH_MEAL to "Pendant",
        MealInstruction.AFTER_MEAL to "Après",
        MealInstruction.NONE to "Peu importe"
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        options.forEach { (meal, label) ->
            val isSelected = selectedMeal == meal
            val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            val iconTint = if (isSelected) MaterialTheme.colorScheme.onPrimary else primary

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.RadioButton) { onSelectMeal(meal) }
                    .testTag("wizard_meal_${meal.name}"),
                shape = RoundedCornerShape(24.dp),
                color = if (isSelected) primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Expressive pictograms illustrating meal timing
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when (meal) {
                            MealInstruction.BEFORE_MEAL -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Medication, null, tint = iconTint, modifier = Modifier.size(18.dp))
                                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = iconTint, modifier = Modifier.size(14.dp))
                                Icon(Icons.Outlined.Restaurant, null, tint = iconTint, modifier = Modifier.size(18.dp))
                            }
                            MealInstruction.WITH_MEAL ->
                                Icon(Icons.Outlined.Restaurant, null, tint = iconTint, modifier = Modifier.size(26.dp))
                            MealInstruction.AFTER_MEAL -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Restaurant, null, tint = iconTint, modifier = Modifier.size(18.dp))
                                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = iconTint, modifier = Modifier.size(14.dp))
                                Icon(Icons.Outlined.Medication, null, tint = iconTint, modifier = Modifier.size(18.dp))
                            }
                            MealInstruction.NONE ->
                                Icon(Icons.Outlined.AllInclusive, null, tint = iconTint, modifier = Modifier.size(26.dp))
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = fg,
                        modifier = Modifier.weight(1f)
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Choisi",
                            tint = fg,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
        WizardErrorInline(error)
    }
}

/** Step 5: Quels jours ? (Tous les jours, Certains jours, Tous les quelques jours) */
@Composable
internal fun StepFrequency(
    selectedFrequency: FrequencyType?,
    selectedDays: Set<Int>,
    intervalDays: Int,
    error: String?,
    onSelectFrequency: (FrequencyType) -> Unit,
    onToggleDay: (Int) -> Unit,
    onIntervalChange: (Int) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val options = listOf(
        FrequencyType.DAILY to "Tous les jours",
        FrequencyType.WEEKLY_DAYS to "Certains jours",
        FrequencyType.INTERVAL_DAYS to "Tous les quelques jours"
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        options.forEach { (freq, label) ->
            val isSelected = selectedFrequency == freq
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(70.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.RadioButton) { onSelectFrequency(freq) }
                    .testTag("wizard_freq_${freq.name}"),
                shape = RoundedCornerShape(24.dp),
                color = if (isSelected) primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Choisi",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = selectedFrequency == FrequencyType.WEEKLY_DAYS) {
            MonochromeCard(cornerRadius = 24.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (dayIso in 1..7) {
                        val active = selectedDays.contains(dayIso)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(CircleShape)
                                .clickable { onToggleDay(dayIso) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (active) primary else MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = AppDate.FRENCH_DAYS_INITIAL[dayIso - 1],
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (active) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = selectedFrequency == FrequencyType.INTERVAL_DAYS) {
            MonochromeCard(cornerRadius = 24.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BigCircleStepperButton(
                        icon = Icons.Outlined.Remove,
                        contentDescription = "Moins",
                        enabled = intervalDays > 2,
                        testTag = "wizard_interval_minus",
                        onClick = { onIntervalChange((intervalDays - 1).coerceAtLeast(2)) }
                    )
                    Text(
                        text = "Tous les $intervalDays jours",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    BigCircleStepperButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = "Plus",
                        enabled = intervalDays < 30,
                        testTag = "wizard_interval_plus",
                        onClick = { onIntervalChange((intervalDays + 1).coerceAtMost(30)) }
                    )
                }
            }
        }

        WizardErrorInline(error)
    }
}

/** Step 6: Pendant combien de temps ? (3, 5, 7, 10 jours, Autre nombre, Sans fin) */
@Composable
internal fun StepDuration(
    selectedType: DurationType?,
    durationDays: Int?,
    isCustomDays: Boolean,
    error: String?,
    onSelectPresetDays: (Int) -> Unit,
    onSelectCustomDays: () -> Unit,
    onCustomDaysChange: (Int) -> Unit,
    onSelectContinuous: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val presets = listOf(3, 5, 7, 10)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in 0..1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                for (col in 0..1) {
                    val preset = presets[row * 2 + col]
                    val isSelected = selectedType == DurationType.DAYS_COUNT && !isCustomDays && durationDays == preset
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(68.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(role = Role.RadioButton) { onSelectPresetDays(preset) }
                            .testTag("wizard_duration_$preset"),
                        shape = RoundedCornerShape(24.dp),
                        color = if (isSelected) primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$preset jours",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Autre nombre
        val customSelected = selectedType == DurationType.DAYS_COUNT && isCustomDays
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(role = Role.RadioButton, onClick = onSelectCustomDays)
                .testTag("wizard_duration_custom"),
            shape = RoundedCornerShape(24.dp),
            color = if (customSelected) primary else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (customSelected) 2.dp else 1.dp,
                color = if (customSelected) primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "Autre nombre de jours",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (customSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        AnimatedVisibility(visible = customSelected) {
            val current = durationDays ?: 14
            MonochromeCard(cornerRadius = 24.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BigCircleStepperButton(
                        icon = Icons.Outlined.Remove,
                        contentDescription = "Moins",
                        enabled = current > 1,
                        testTag = "wizard_custom_days_minus",
                        onClick = { onCustomDaysChange((current - 1).coerceAtLeast(1)) }
                    )
                    Text(
                        text = if (current == 1) "1 jour" else "$current jours",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    BigCircleStepperButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = "Plus",
                        enabled = current < 365,
                        testTag = "wizard_custom_days_plus",
                        onClick = { onCustomDaysChange((current + 1).coerceAtMost(365)) }
                    )
                }
            }
        }

        // Sans fin
        val continuousSelected = selectedType == DurationType.CONTINUOUS
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(role = Role.RadioButton, onClick = onSelectContinuous)
                .testTag("wizard_duration_continuous"),
            shape = RoundedCornerShape(24.dp),
            color = if (continuousSelected) primary else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (continuousSelected) 2.dp else 1.dp,
                color = if (continuousSelected) primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AllInclusive,
                    contentDescription = null,
                    tint = if (continuousSelected) MaterialTheme.colorScheme.onPrimary else primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.size(10.dp))
                Text(
                    text = "Sans fin",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (continuousSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        WizardErrorInline(error)
    }
}

/** Step 7: Vérifiez (Résumé avec photo et icônes, chaque ligne modifiable) */
@Composable
internal fun StepSummary(
    name: String,
    photoPath: String?,
    form: MedicationForm,
    quantity: Int,
    dosageText: String,
    moments: Map<DayMoment, AppTime>,
    meal: MealInstruction,
    frequencyType: FrequencyType,
    selectedDays: Set<Int>,
    intervalDays: Int,
    durationType: DurationType,
    durationDays: Int?,
    endDate: AppDate,
    onEditStep: (Int) -> Unit
) {
    val doseLabel = buildString {
        append(form.formatQuantity(quantity.toString()))
        if (dosageText.isNotBlank()) {
            append(" · ")
            append(dosageText.trim())
        }
    }
    val timesLabel = moments.entries
        .sortedBy { it.value.minutesOfDay() }
        .joinToString(", ") { "${it.key.labelFr} ${it.value.formatFr()}" }
    val mealLabel = when (meal) {
        MealInstruction.BEFORE_MEAL -> "Avant le repas"
        MealInstruction.WITH_MEAL -> "Pendant le repas"
        MealInstruction.AFTER_MEAL -> "Après le repas"
        MealInstruction.NONE -> "Peu importe"
    }
    val daysLabel = when (frequencyType) {
        FrequencyType.DAILY -> "Tous les jours"
        FrequencyType.WEEKLY_DAYS -> selectedDays.sorted().joinToString(", ") { AppDate.FRENCH_DAYS_SHORT[it - 1] }
        FrequencyType.INTERVAL_DAYS -> "Tous les $intervalDays jours"
    }
    val durationLabel = when (durationType) {
        DurationType.CONTINUOUS -> "Sans fin"
        DurationType.DAYS_COUNT -> if ((durationDays ?: 1) == 1) "1 jour" else "$durationDays jours"
        DurationType.END_DATE -> "Jusqu'au ${endDate.formatNumericFr()}"
    }

    MonochromeCard(cornerRadius = 28.dp) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            SummaryEditRow(
                leading = {
                    MedicationPhotoCircle(
                        photoPath = photoPath,
                        fallbackIcon = Icons.Outlined.Medication,
                        contentDescription = name,
                        size = 54.dp,
                        iconSize = 26.dp
                    )
                },
                label = "Médicament",
                value = name,
                showDivider = true,
                onClick = { onEditStep(0) }
            )
            SummaryEditRow(
                icon = iconForForm(form),
                label = "Combien",
                value = doseLabel,
                showDivider = true,
                onClick = { onEditStep(1) }
            )
            SummaryEditRow(
                icon = Icons.Outlined.Schedule,
                label = "Quand",
                value = timesLabel,
                showDivider = true,
                onClick = { onEditStep(2) }
            )
            SummaryEditRow(
                icon = Icons.Outlined.Restaurant,
                label = "Repas",
                value = mealLabel,
                showDivider = true,
                onClick = { onEditStep(3) }
            )
            SummaryEditRow(
                icon = Icons.Outlined.CalendarMonth,
                label = "Jours",
                value = daysLabel,
                showDivider = true,
                onClick = { onEditStep(4) }
            )
            SummaryEditRow(
                icon = Icons.Outlined.AllInclusive,
                label = "Durée",
                value = durationLabel,
                showDivider = false,
                onClick = { onEditStep(5) }
            )
        }
    }
}

/** Confirmation view shown right after saving */
@Composable
internal fun WizardSavedConfirmation(
    medicationName: String,
    photoPath: String?,
    firstReminderLabel: String?,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
    onDone: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val scale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "saved_check_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .scale(scale)
                .clip(CircleShape)
                .background(primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Enregistré",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(56.dp)
            )
        }

        Text(
            text = "Médicament enregistré !",
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("wizard_saved_title")
        )

        MonochromeCard(cornerRadius = 28.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MedicationPhotoCircle(
                    photoPath = photoPath,
                    fallbackIcon = Icons.Outlined.Medication,
                    contentDescription = medicationName,
                    size = 58.dp,
                    iconSize = 26.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = medicationName,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = firstReminderLabel?.let { "Premier rappel : $it" }
                            ?: "Rappel programmé",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                        color = primary
                    )
                }
            }
        }

        ListenPillButton(
            isSpeaking = isSpeaking,
            onClick = onSpeak,
            testTag = "wizard_saved_listen_button"
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = onDone,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .testTag("wizard_saved_done_button")
        ) {
            Text(
                text = "Terminé",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
private fun BigCircleStepperButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = if (enabled) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun SummaryEditRow(
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    label: String,
    value: String,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (leading != null) {
                leading()
            } else if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = "Modifier $label",
                tint = primary,
                modifier = Modifier.size(22.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }
    }
}
