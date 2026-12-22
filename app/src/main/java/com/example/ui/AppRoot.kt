package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.ReminderReliability
import com.example.ui.components.MonochromeBackdrop
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MedicationFilter
import com.example.ui.screens.MedicationWizardSheet
import com.example.ui.screens.MedicationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.state.AppTab
import com.example.ui.state.MainViewModel
import com.example.ui.state.MedicationDraft
import com.example.ui.state.SyncStatus
import com.example.ui.theme.LocalSaugeColors
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

private data class NavDestination(
    val tab: AppTab,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val Destinations = listOf(
    NavDestination(
        tab = AppTab.TODAY,
        label = "Aujourd'hui",
        icon = Icons.Outlined.Home,
        testTag = "nav_today"
    ),
    NavDestination(
        tab = AppTab.MEDICATIONS,
        label = "Médicaments",
        icon = Icons.Outlined.Medication,
        testTag = "nav_medications"
    ),
    NavDestination(
        tab = AppTab.HISTORY,
        label = "Historique",
        icon = Icons.Outlined.DateRange,
        testTag = "nav_history"
    ),
    NavDestination(
        tab = AppTab.SETTINGS,
        label = "Réglages",
        icon = Icons.Outlined.Tune,
        testTag = "nav_settings"
    )
)

private fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val auth = runCatching { Firebase.auth }.getOrNull()
    if (auth == null) {
        trySend(null)
        close()
        return@callbackFlow
    }
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    trySend(auth.currentUser)
    auth.addAuthStateListener(listener)
    awaitClose { auth.removeAuthStateListener(listener) }
}

@Composable
fun AppRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val currentUser by remember { authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = runCatching { Firebase.auth.currentUser }.getOrNull())

    var lastCrashTrace by remember(context) {
        mutableStateOf(com.example.util.StartupCrashLog.getLastCrash(context))
    }

    lastCrashTrace?.let { trace ->
        AlertDialog(
            onDismissRequest = {
                com.example.util.StartupCrashLog.clearLastCrash(context)
                lastCrashTrace = null
            },
            title = { Text("Rapport d'erreur détecté") },
            text = {
                Text(
                    text = trace.lines().take(6).joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        runCatching {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Sauge crash log", trace))
                        }
                        com.example.util.StartupCrashLog.clearLastCrash(context)
                        lastCrashTrace = null
                    }
                ) {
                    Text("Copier et fermer")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        com.example.util.StartupCrashLog.clearLastCrash(context)
                        lastCrashTrace = null
                    }
                ) {
                    Text("Fermer")
                }
            }
        )
    }

    var authStep by remember { mutableStateOf("welcome") }
    var pendingAuthMeta by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }

    val user = currentUser
    if (user == null) {
        when (authStep) {
            "signup" -> AuthScreen(
                isSignUpMode = true,
                onSwitchMode = { toSignUp -> authStep = if (toSignUp) "signup" else "signin" },
                onBack = { authStep = "welcome" },
                onBeforeAuth = { firstName, lastName, isSignUp ->
                    pendingAuthMeta = Triple(firstName, lastName, isSignUp)
                },
                onAuthFailed = { pendingAuthMeta = null },
                onAuthenticated = { firstName, lastName, isSignUp ->
                    pendingAuthMeta = Triple(firstName, lastName, isSignUp)
                }
            )
            "signin" -> AuthScreen(
                isSignUpMode = false,
                onSwitchMode = { toSignUp -> authStep = if (toSignUp) "signup" else "signin" },
                onBack = { authStep = "welcome" },
                onBeforeAuth = { firstName, lastName, isSignUp ->
                    pendingAuthMeta = Triple(firstName, lastName, isSignUp)
                },
                onAuthFailed = { pendingAuthMeta = null },
                onAuthenticated = { firstName, lastName, isSignUp ->
                    pendingAuthMeta = Triple(firstName, lastName, isSignUp)
                }
            )
            else -> WelcomeScreen(
                onStartClick = { authStep = "signup" },
                onExistingAccountClick = { authStep = "signin" }
            )
        }
        return
    }

    androidx.compose.runtime.key(user.uid) {
        AuthenticatedAppRoot(
            user = user,
            credentialManager = credentialManager,
            pendingAuthMeta = pendingAuthMeta,
            onClearPendingAuthMeta = { pendingAuthMeta = null },
            onResetAuthFlow = { authStep = "welcome" },
            viewModel = viewModel
        )
    }
}

@Composable
private fun AuthenticatedAppRoot(
    user: FirebaseUser,
    credentialManager: CredentialManager?,
    pendingAuthMeta: Triple<String, String, Boolean>?,
    onClearPendingAuthMeta: () -> Unit,
    onResetAuthFlow: () -> Unit,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(user.uid) {
        val meta = pendingAuthMeta
        viewModel.onUserAuthenticated(
            firstName = meta?.first.orEmpty(),
            lastName = meta?.second.orEmpty(),
            isSignUp = meta?.third ?: false
        )
        onClearPendingAuthMeta()
    }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val todayDate by viewModel.todayDate.collectAsStateWithLifecycle()
    val todayDoses by viewModel.todayDoses.collectAsStateWithLifecycle()
    val last7DaysDoses by viewModel.last7DaysDoses.collectAsStateWithLifecycle()
    val currentWeekDoses by viewModel.currentWeekDoses.collectAsStateWithLifecycle()
    val allMedications by viewModel.allMedications.collectAsStateWithLifecycle()
    val historyMonth by viewModel.historyMonth.collectAsStateWithLifecycle()
    val historySelectedDate by viewModel.historySelectedDate.collectAsStateWithLifecycle()
    val monthAdherence by viewModel.monthAdherence.collectAsStateWithLifecycle()
    val selectedDayDoses by viewModel.selectedDayDoses.collectAsStateWithLifecycle()
    val yearMonthSummaries by viewModel.yearMonthSummaries.collectAsStateWithLifecycle()
    val nextUpcomingDoseLabel by viewModel.nextUpcomingDoseLabel.collectAsStateWithLifecycle()
    val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val reliability by viewModel.reliability.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val undoEvent by viewModel.undoEvent.collectAsStateWithLifecycle()
    val pendingSkip by viewModel.pendingSkipConfirmation.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val isAccountBusy by viewModel.isAccountBusy.collectAsStateWithLifecycle()

    var wizardDraft by remember { mutableStateOf<MedicationDraft?>(null) }
    var medInitialFilter by remember { mutableStateOf(MedicationFilter.ALL) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshDateAndReliability()
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !reliability.notificationsGranted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ReminderReliability.openNotificationSettings(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDateAndReliability()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(feedback) {
        feedback?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(undoEvent) {
        undoEvent?.let { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = "Annuler",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoLastDoseAction()
            } else {
                viewModel.clearUndoEvent()
            }
        }
    }

    BackHandler(enabled = selectedTab != AppTab.TODAY) {
        viewModel.selectTab(AppTab.TODAY)
    }

    if (settingsLoaded && !settings.onboardingCompleted) {
        OnboardingScreen(onFinish = viewModel::completeOnboarding)
        return
    }

    MonochromeBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = if (useRail) 12.dp else 8.dp)
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            actionColor = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        FloatingPillNavBar(
                            selectedTab = selectedTab,
                            onSelectTab = viewModel::selectTab
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = 0.dp,
                            start = 0.dp,
                            end = 0.dp,
                            bottom = if (useRail) 0.dp else innerPadding.calculateBottomPadding()
                        )
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            Destinations.forEach { dest ->
                                val selected = selectedTab == dest.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = dest.icon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Crossfade(
                            targetState = selectedTab,
                            animationSpec = tween(180),
                            label = "tab_crossfade"
                        ) { tab ->
                            when (tab) {
                                AppTab.TODAY -> TodayScreen(
                                    todayDate = todayDate,
                                    doses = todayDoses,
                                    last7DaysDoses = last7DaysDoses,
                                    medications = allMedications,
                                    nextUpcomingDoseLabel = nextUpcomingDoseLabel,
                                    snoozeMinutes = settings.snoozeMinutes,
                                    reliability = reliability,
                                    onToggleTaken = viewModel::toggleDoseTaken,
                                    onSetStatus = viewModel::setDoseStatus,
                                    onRequestSkip = viewModel::requestSkipConfirmation,
                                    onSnooze = viewModel::snoozeDose,
                                    onAddMedicationClick = { wizardDraft = MedicationDraft() },
                                    onNavigateMedications = { filterKey ->
                                        medInitialFilter = when (filterKey) {
                                            "ACTIVE" -> MedicationFilter.ACTIVE
                                            "FINISHED" -> MedicationFilter.FINISHED
                                            else -> MedicationFilter.ALL
                                        }
                                        viewModel.selectTab(AppTab.MEDICATIONS)
                                    },
                                    onNavigateHistory = { viewModel.selectTab(AppTab.HISTORY) },
                                    onNavigateSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                    onRequestNotifications = requestNotifications,
                                    onOpenExactAlarms = { ReminderReliability.openExactAlarmSettings(context) }
                                )
                                AppTab.MEDICATIONS -> MedicationsScreen(
                                    medications = allMedications,
                                    initialFilter = medInitialFilter,
                                    onAddClick = { wizardDraft = MedicationDraft() },
                                    onEditClick = { wizardDraft = MedicationDraft.fromEntity(it) },
                                    onToggleActive = viewModel::toggleMedicationActive,
                                    onDelete = viewModel::deleteMedication
                                )
                                AppTab.HISTORY -> HistoryScreen(
                                    todayDate = todayDate,
                                    monthAnchor = historyMonth,
                                    selectedDate = historySelectedDate,
                                    adherenceMap = monthAdherence,
                                    currentWeekDoses = currentWeekDoses,
                                    last7DaysDoses = last7DaysDoses,
                                    selectedDayDoses = selectedDayDoses,
                                    yearMonthSummaries = yearMonthSummaries,
                                    onChangeMonth = viewModel::changeHistoryMonth,
                                    onSelectDate = viewModel::selectHistoryDate,
                                    onToggleDoseTaken = viewModel::toggleDoseTaken
                                )
                                AppTab.SETTINGS -> {
                                    val fullName = listOfNotNull(
                                        userProfile?.firstName?.takeIf { it.isNotBlank() },
                                        userProfile?.lastName?.takeIf { it.isNotBlank() }
                                    ).joinToString(" ").ifBlank { user.displayName.orEmpty() }
                                    SettingsScreen(
                                        settings = settings,
                                        reliability = reliability,
                                        onSoundChange = viewModel::setSoundEnabled,
                                        onVibrationChange = viewModel::setVibrationEnabled,
                                        onSnoozeChange = viewModel::setSnoozeMinutes,
                                        onThemeChange = viewModel::setThemeMode,
                                        onRequestNotifications = requestNotifications,
                                        onOpenExactAlarms = { ReminderReliability.openExactAlarmSettings(context) },
                                        onOpenBatterySettings = { ReminderReliability.openBatteryOptimizationSettings(context) },
                                        onTestNotification = viewModel::sendTestNotification,
                                        accountName = fullName,
                                        accountEmail = userProfile?.email?.takeIf { it.isNotBlank() } ?: user.email,
                                        syncStatusLabel = syncStatus.labelFr,
                                        isSyncing = syncStatus == SyncStatus.SYNCING || isAccountBusy,
                                        onSyncNow = viewModel::syncNow,
                                        onSignOut = {
                                            viewModel.signOut(credentialManager, onComplete = onResetAuthFlow)
                                        },
                                        onDeleteAccount = {
                                            viewModel.deleteAccount(credentialManager, onComplete = onResetAuthFlow)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    wizardDraft?.let { draft ->
        MedicationWizardSheet(
            initialDraft = draft,
            onDismiss = { wizardDraft = null },
            onSave = { updated, onSaved ->
                viewModel.saveMedication(updated, onSaved)
            }
        )
    }

    pendingSkip?.let { skip ->
        AlertDialog(
            onDismissRequest = viewModel::dismissSkipConfirmation,
            title = {
                Text(
                    text = "Ne pas prendre ${skip.medicationName} ?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "La prise de ${skip.timeString} (${skip.doseLabel}) sera notée comme ignorée et les rappels s'arrêteront.\n\nNe doublez jamais la dose à la prochaine prise.",
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmSkip,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("confirm_skip_button")
                ) {
                    Text("Je ne le prends pas")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissSkipConfirmation,
                    modifier = Modifier.testTag("cancel_skip_button")
                ) {
                    Text("Annuler")
                }
            }
        )
    }
}

/**
 * Floating white rounded pill navigation bar matching the reference image,
 * with generous safe-area handling via navigationBarsPadding().
 */
@Composable
private fun FloatingPillNavBar(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val isDark = LocalSaugeColors.current.isDark
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .height(68.dp),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = if (isDark) 0.dp else 1.5.dp,
            border = if (isDark) BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant) else null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Destinations.forEach { dest ->
                    val selected = selectedTab == dest.tab
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                        animationSpec = tween(180),
                        label = "nav_pill_bg"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "nav_pill_fg"
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(50))
                            .background(pillBg)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelectTab(dest.tab) }
                            )
                            .testTag(dest.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                                ),
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
