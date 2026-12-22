package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.AppDate
import com.example.data.model.AppTime
import com.example.data.model.DurationType
import com.example.data.model.FrequencyType
import com.example.data.model.MealInstruction
import com.example.data.model.MedicationForm
import com.example.ui.components.MonochromeBackdrop
import com.example.ui.state.MedicationDraft
import com.example.util.ListenPillButton
import com.example.util.MedicationPhotoHelper
import com.example.util.rememberSpeechReader
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private const val TOTAL_STEPS = 7

private val STEP_TITLES = listOf(
    "Quel médicament ?",
    "Combien à chaque fois ?",
    "Quand le prendre ?",
    "Avec le repas ?",
    "Quels jours ?",
    "Pendant combien de temps ?",
    "Vérifiez"
)

private val STEP_SPEECH = listOf(
    "Quel médicament ? Photographiez la boîte, puis écrivez ou dites le nom du médicament.",
    "Combien à chaque fois ? Choisissez la forme en image, puis appuyez sur plus ou moins pour indiquer combien. Le dosage en milligrammes est facultatif.",
    "Quand le prendre ? Touchez Matin, Midi, Soir ou Nuit. Vous pouvez choisir plusieurs moments et changer chaque heure.",
    "Avec le repas ? Choisissez Avant, Pendant, Après ou Peu importe.",
    "Quels jours ? Choisissez Tous les jours, Certains jours ou Tous les quelques jours.",
    "Pendant combien de temps ? Choisissez 3, 5, 7, 10 jours, un autre nombre ou sans fin.",
    "Vérifiez votre médicament. Touchez une ligne pour la changer, puis appuyez sur Enregistrer."
)

@Composable
fun MedicationWizardSheet(
    initialDraft: MedicationDraft,
    onDismiss: () -> Unit,
    onSave: (MedicationDraft, (String?) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val speechReader = rememberSpeechReader()
    val isEditing = initialDraft.id != 0L

    // Nothing preselected for dose, time, meal, frequency, or duration when creating a new medication
    var currentStep by remember(initialDraft) { mutableIntStateOf(0) }
    var returningToSummary by remember { mutableStateOf(false) }
    var savedReminderLabel by remember { mutableStateOf<String?>(null) }
    var isSaved by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    var name by remember(initialDraft) { mutableStateOf(initialDraft.name) }
    var photoPath by remember(initialDraft) { mutableStateOf(initialDraft.photoPath) }
    var selectedForm by remember(initialDraft) {
        mutableStateOf<MedicationForm?>(if (isEditing) initialDraft.form else null)
    }
    var quantity by remember(initialDraft) {
        mutableIntStateOf(if (isEditing) initialDraft.quantity.toIntOrNull()?.coerceAtLeast(1) ?: 1 else 0)
    }
    var dosageText by remember(initialDraft) { mutableStateOf(initialDraft.dosage) }

    val selectedMoments = remember(initialDraft) {
        mutableStateMapOf<DayMoment, AppTime>().apply {
            if (isEditing && initialDraft.times.isNotEmpty()) {
                initialDraft.times.forEach { t ->
                    val moment = when {
                        t.hour < 11 -> DayMoment.MORNING
                        t.hour < 16 -> DayMoment.NOON
                        t.hour < 21 -> DayMoment.EVENING
                        else -> DayMoment.NIGHT
                    }
                    put(moment, t)
                }
            }
        }
    }

    var selectedMeal by remember(initialDraft) {
        mutableStateOf<MealInstruction?>(if (isEditing) initialDraft.mealInstruction else null)
    }
    var selectedFrequency by remember(initialDraft) {
        mutableStateOf<FrequencyType?>(if (isEditing) initialDraft.frequencyType else null)
    }
    var selectedDays by remember(initialDraft) {
        mutableStateOf(if (isEditing) initialDraft.selectedDays else emptySet())
    }
    var intervalDays by remember(initialDraft) {
        mutableIntStateOf(if (isEditing) initialDraft.intervalDays.coerceAtLeast(2) else 2)
    }

    var selectedDurationType by remember(initialDraft) {
        mutableStateOf<DurationType?>(if (isEditing) initialDraft.durationType else null)
    }
    var durationDays by remember(initialDraft) {
        mutableStateOf<Int?>(
            if (isEditing && initialDraft.durationType == DurationType.DAYS_COUNT) initialDraft.durationDays else null
        )
    }
    var isCustomDays by remember(initialDraft) {
        mutableStateOf(
            isEditing &&
                initialDraft.durationType == DurationType.DAYS_COUNT &&
                initialDraft.durationDays !in listOf(3, 5, 7, 10)
        )
    }
    val startDate = remember(initialDraft) { initialDraft.startDate }
    val endDate = remember(initialDraft) { initialDraft.endDate }

    // Inline simple errors
    var nameError by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var quantityError by remember { mutableStateOf<String?>(null) }
    var momentError by remember { mutableStateOf<String?>(null) }
    var mealError by remember { mutableStateOf<String?>(null) }
    var frequencyError by remember { mutableStateOf<String?>(null) }
    var durationError by remember { mutableStateOf<String?>(null) }

    var showPhotoDialog by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    // Stop voice readout when step changes
    LaunchedEffect(currentStep, isSaved) {
        speechReader.stop()
    }

    // Photo picker (zero permission) & camera capture
    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = MedicationPhotoHelper.savePhotoFromUri(context, uri)
                if (saved != null) photoPath = saved
            }
        }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null) {
            scope.launch {
                val saved = MedicationPhotoHelper.savePhotoFromFile(context, file)
                if (saved != null) photoPath = saved
            }
        } else {
            file?.delete()
        }
    }

    val launchCamera: () -> Unit = {
        runCatching {
            val file = MedicationPhotoHelper.createTempCameraFile(context)
            pendingCameraFile = file
            takePhotoLauncher.launch(MedicationPhotoHelper.getUriForFile(context, file))
        }.onFailure {
            pendingCameraFile?.delete()
            pendingCameraFile = null
            nameError = "Appareil photo indisponible."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera()
        else nameError = "Autorisez l'appareil photo ou choisissez une image."
    }

    val requestCameraPhoto: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCamera()
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    // Voice dictation via system speech recognizer (zero RECORD_AUDIO permission required)
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                name = spoken.replaceFirstChar { it.uppercaseChar() }
                nameError = null
            }
        }
    }

    val launchVoiceInput: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.FRANCE.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Dites le nom du médicament")
        }
        runCatching {
            voiceLauncher.launch(intent)
        }.onFailure {
            nameError = "Dictée vocale indisponible sur ce téléphone."
        }
    }

    val openTimePicker: (DayMoment, AppTime) -> Unit = { moment, initial ->
        TimePickerDialog(
            context,
            { _, hour, minute ->
                selectedMoments[moment] = AppTime(hour, minute)
                momentError = null
            },
            initial.hour,
            initial.minute,
            true
        ).show()
    }

    val handleBack: () -> Unit = {
        speechReader.stop()
        when {
            isSaved -> onDismiss()
            returningToSummary -> {
                returningToSummary = false
                currentStep = TOTAL_STEPS - 1
            }
            currentStep > 0 -> currentStep--
            else -> onDismiss()
        }
    }

    BackHandler(onBack = handleBack)

    val validateCurrentStep: () -> Boolean = {
        when (currentStep) {
            0 -> {
                if (name.trim().isEmpty()) {
                    nameError = "Écrivez ou dites le nom du médicament."
                    false
                } else {
                    nameError = null
                    true
                }
            }
            1 -> {
                var ok = true
                if (selectedForm == null) {
                    formError = "Choisissez une forme ci-dessus."
                    ok = false
                } else formError = null
                if (quantity <= 0) {
                    quantityError = "Appuyez sur + pour choisir combien."
                    ok = false
                } else quantityError = null
                ok
            }
            2 -> {
                if (selectedMoments.isEmpty()) {
                    momentError = "Choisissez au moins un moment."
                    false
                } else {
                    momentError = null
                    true
                }
            }
            3 -> {
                if (selectedMeal == null) {
                    mealError = "Choisissez un choix autour du repas."
                    false
                } else {
                    mealError = null
                    true
                }
            }
            4 -> {
                when (selectedFrequency) {
                    null -> {
                        frequencyError = "Choisissez les jours de prise."
                        false
                    }
                    FrequencyType.WEEKLY_DAYS -> {
                        if (selectedDays.isEmpty()) {
                            frequencyError = "Choisissez au moins un jour."
                            false
                        } else {
                            frequencyError = null
                            true
                        }
                    }
                    else -> {
                        frequencyError = null
                        true
                    }
                }
            }
            5 -> {
                if (selectedDurationType == null ||
                    (selectedDurationType == DurationType.DAYS_COUNT && (durationDays ?: 0) <= 0)
                ) {
                    durationError = "Choisissez une durée."
                    false
                } else {
                    durationError = null
                    true
                }
            }
            else -> true
        }
    }

    val handlePrimaryAction: () -> Unit = {
        speechReader.stop()
        if (currentStep == TOTAL_STEPS - 1) {
            if (!isSaving) {
                isSaving = true
                val finalDraft = MedicationDraft(
                    id = initialDraft.id,
                    name = name.trim(),
                    dosage = dosageText.trim(),
                    form = selectedForm ?: MedicationForm.TABLET,
                    quantity = quantity.coerceAtLeast(1).toString(),
                    frequencyType = selectedFrequency ?: FrequencyType.DAILY,
                    selectedDays = selectedDays.ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) },
                    intervalDays = intervalDays.coerceAtLeast(2),
                    times = selectedMoments.values.distinct().sorted(),
                    startDate = startDate,
                    durationType = selectedDurationType ?: DurationType.CONTINUOUS,
                    durationDays = (durationDays ?: 7).coerceAtLeast(1),
                    endDate = endDate,
                    mealInstruction = selectedMeal ?: MealInstruction.NONE,
                    isActive = initialDraft.isActive,
                    photoPath = photoPath
                )
                onSave(finalDraft) { firstReminder ->
                    savedReminderLabel = firstReminder
                    isSaving = false
                    isSaved = true
                }
            }
        } else if (validateCurrentStep()) {
            if (returningToSummary) {
                returningToSummary = false
                currentStep = TOTAL_STEPS - 1
            } else {
                currentStep++
            }
        }
    }

    MonochromeBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 20.dp)
            ) {
                if (isSaved) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        val confirmSpoken = savedReminderLabel?.let {
                            "Médicament $name enregistré ! Premier rappel $it."
                        } ?: "Médicament $name enregistré !"
                        WizardSavedConfirmation(
                            medicationName = name.trim(),
                            photoPath = photoPath,
                            firstReminderLabel = savedReminderLabel,
                            isSpeaking = speechReader.isSpeaking,
                            onSpeak = {
                                if (speechReader.isSpeaking) speechReader.stop()
                                else speechReader.speak(confirmSpoken)
                            },
                            onDone = {
                                speechReader.stop()
                                onDismiss()
                            }
                        )
                    }
                } else {
                    // Top bar: Back button + Écouter pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .height(52.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = handleBack)
                                .testTag("wizard_back_button"),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Retour",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Retour",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        ListenPillButton(
                            isSpeaking = speechReader.isSpeaking,
                            onClick = {
                                if (speechReader.isSpeaking) speechReader.stop()
                                else speechReader.speak(STEP_SPEECH[currentStep])
                            },
                            testTag = "wizard_listen_button"
                        )
                    }

                    // Progress bar (7 clean green segments)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            repeat(TOTAL_STEPS) { idx ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (idx <= currentStep) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                )
                            }
                        }
                        Text(
                            text = "Étape ${currentStep + 1} sur $TOTAL_STEPS",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Scrollable single-question body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Text(
                            text = STEP_TITLES[currentStep],
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 30.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.6).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        AnimatedContent(
                            targetState = currentStep,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "wizard_step_anim"
                        ) { step ->
                            when (step) {
                                0 -> StepNameAndPhoto(
                                    name = name,
                                    photoPath = photoPath,
                                    nameError = nameError,
                                    onNameChange = {
                                        name = it
                                        nameError = null
                                    },
                                    onPhotoClick = { showPhotoDialog = true },
                                    onRemovePhoto = { photoPath = null },
                                    onVoiceInputClick = launchVoiceInput
                                )
                                1 -> StepDoseAndForm(
                                    selectedForm = selectedForm,
                                    quantity = quantity,
                                    dosageText = dosageText,
                                    formError = formError,
                                    quantityError = quantityError,
                                    onSelectForm = {
                                        selectedForm = it
                                        formError = null
                                    },
                                    onQuantityChange = {
                                        quantity = it
                                        if (it > 0) quantityError = null
                                    },
                                    onDosageChange = { dosageText = it }
                                )
                                2 -> StepMomentsAndTimes(
                                    selectedMoments = selectedMoments,
                                    error = momentError,
                                    onToggleMoment = { moment ->
                                        if (selectedMoments.containsKey(moment)) {
                                            selectedMoments.remove(moment)
                                        } else {
                                            selectedMoments[moment] = moment.defaultTime
                                        }
                                        momentError = null
                                    },
                                    onEditTime = openTimePicker
                                )
                                3 -> StepMealTiming(
                                    selectedMeal = selectedMeal,
                                    error = mealError,
                                    onSelectMeal = {
                                        selectedMeal = it
                                        mealError = null
                                    }
                                )
                                4 -> StepFrequency(
                                    selectedFrequency = selectedFrequency,
                                    selectedDays = selectedDays,
                                    intervalDays = intervalDays,
                                    error = frequencyError,
                                    onSelectFrequency = {
                                        selectedFrequency = it
                                        frequencyError = null
                                    },
                                    onToggleDay = { dayIso ->
                                        selectedDays = if (selectedDays.contains(dayIso)) selectedDays - dayIso
                                        else selectedDays + dayIso
                                        frequencyError = null
                                    },
                                    onIntervalChange = { intervalDays = it }
                                )
                                5 -> StepDuration(
                                    selectedType = selectedDurationType,
                                    durationDays = durationDays,
                                    isCustomDays = isCustomDays,
                                    error = durationError,
                                    onSelectPresetDays = { preset ->
                                        selectedDurationType = DurationType.DAYS_COUNT
                                        durationDays = preset
                                        isCustomDays = false
                                        durationError = null
                                    },
                                    onSelectCustomDays = {
                                        selectedDurationType = DurationType.DAYS_COUNT
                                        if (durationDays == null) durationDays = 14
                                        isCustomDays = true
                                        durationError = null
                                    },
                                    onCustomDaysChange = { days ->
                                        durationDays = days
                                        durationError = null
                                    },
                                    onSelectContinuous = {
                                        selectedDurationType = DurationType.CONTINUOUS
                                        isCustomDays = false
                                        durationError = null
                                    }
                                )
                                else -> StepSummary(
                                    name = name.trim(),
                                    photoPath = photoPath,
                                    form = selectedForm ?: MedicationForm.TABLET,
                                    quantity = quantity.coerceAtLeast(1),
                                    dosageText = dosageText,
                                    moments = selectedMoments.toMap(),
                                    meal = selectedMeal ?: MealInstruction.NONE,
                                    frequencyType = selectedFrequency ?: FrequencyType.DAILY,
                                    selectedDays = selectedDays,
                                    intervalDays = intervalDays,
                                    durationType = selectedDurationType ?: DurationType.CONTINUOUS,
                                    durationDays = durationDays,
                                    endDate = endDate,
                                    onEditStep = { target ->
                                        returningToSummary = true
                                        currentStep = target
                                    }
                                )
                            }
                        }
                    }

                    // Pinned bottom button ALWAYS visible above keyboard (imePadding on parent)
                    Button(
                        onClick = handlePrimaryAction,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 14.dp)
                            .height(60.dp)
                            .testTag("wizard_next_save_button")
                    ) {
                        Text(
                            text = when {
                                currentStep == TOTAL_STEPS - 1 -> "Enregistrer"
                                returningToSummary -> "Valider"
                                else -> "Continuer"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }

    if (showPhotoDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    "Photo du médicament",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                showPhotoDialog = false
                                requestCameraPhoto()
                            }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddAPhoto,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            "Prendre une photo",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
                        )
                    }
                    HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                showPhotoDialog = false
                                pickPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            "Choisir une image",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPhotoDialog = false }) {
                    Text(
                        "Fermer",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        )
    }
}
