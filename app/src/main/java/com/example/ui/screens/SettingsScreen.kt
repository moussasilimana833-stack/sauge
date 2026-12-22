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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppSettings
import com.example.data.model.ReliabilityStatus
import com.example.data.model.ThemeMode
import com.example.ui.components.AlertDot
import com.example.ui.components.MonochromeCard
import com.example.ui.components.MonochromePillButton
import com.example.ui.theme.LocalSaugeColors

@Composable
fun SettingsScreen(
    settings: AppSettings,
    reliability: ReliabilityStatus,
    onSoundChange: (Boolean) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onSnoozeChange: (Int) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarms: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onTestNotification: () -> Unit,
    accountName: String? = null,
    accountEmail: String? = null,
    syncStatusLabel: String = "Sauvegardé",
    isSyncing: Boolean = false,
    onSyncNow: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    onDeleteAccount: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showSnoozeDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showBatteryDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val permissionsMissing = !reliability.notificationsGranted ||
        (reliability.needsExactAlarmPermissionApi && !reliability.exactAlarmsGranted)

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
        // Large bold title only (exact match to reference image)
        item(key = "header") {
            Text(
                text = "Réglages",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.0).sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Section 1: Rappels
        item(key = "rappels_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Rappels",
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp)
                )
                MonochromeCard(cornerRadius = 28.dp) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        CheckboxSettingsRow(
                            title = "Son",
                            subtitle = "Jouer un son à chaque prise",
                            checked = settings.soundEnabled,
                            onCheckedChange = onSoundChange,
                            testTag = "settings_sound_switch"
                        )
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        CheckboxSettingsRow(
                            title = "Vibration",
                            subtitle = "Vibrer avec la notification",
                            checked = settings.vibrationEnabled,
                            onCheckedChange = onVibrationChange,
                            testTag = "settings_vibration_switch"
                        )
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        IconChevronSettingsRow(
                            icon = Icons.Outlined.Schedule,
                            title = "Durée du report",
                            subtitle = "${settings.snoozeMinutes} minutes",
                            showAlertDot = false,
                            testTag = "settings_snooze_row",
                            onClick = { showSnoozeDialog = true }
                        )
                    }
                }
            }
        }

        // Section 2: Apparence et fiabilité
        item(key = "appearance_reliability_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Apparence et fiabilité",
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp)
                )
                MonochromeCard(cornerRadius = 28.dp) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        IconChevronSettingsRow(
                            icon = Icons.Outlined.Tune,
                            title = "Thème",
                            subtitle = settings.themeMode.labelFr,
                            showAlertDot = false,
                            testTag = "settings_theme_row",
                            onClick = { showThemeDialog = true }
                        )
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        IconChevronSettingsRow(
                            icon = Icons.Outlined.Check,
                            title = "Autorisations",
                            subtitle = "Notifications et alarmes",
                            showAlertDot = permissionsMissing,
                            testTag = "reliability_notif_row",
                            onClick = { showPermissionsDialog = true }
                        )
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        IconChevronSettingsRow(
                            icon = Icons.Outlined.Home,
                            title = "Batterie",
                            subtitle = "Éviter le blocage des rappels",
                            showAlertDot = !reliability.batteryOptimizationIgnored,
                            testTag = "reliability_battery_row",
                            onClick = { showBatteryDialog = true }
                        )
                    }
                }
            }
        }

        // Section 3: Compte (Firebase Auth & Cloud Sync)
        if (onSignOut != null || onDeleteAccount != null) {
            item(key = "account_section") {
                val sauge = LocalSaugeColors.current
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Compte",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                    MonochromeCard(cornerRadius = 28.dp) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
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
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = accountName?.takeIf { it.isNotBlank() } ?: "Mon compte Sauge",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = accountEmail?.takeIf { it.isNotBlank() } ?: syncStatusLabel,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (onSyncNow != null) {
                                HorizontalDivider(
                                    thickness = 0.8.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isSyncing, onClick = onSyncNow)
                                        .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
                                        .testTag("settings_sync_now_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.2.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.CloudSync,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Synchroniser maintenant",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = syncStatusLabel,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (onSignOut != null) {
                                HorizontalDivider(
                                    thickness = 0.8.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                IconChevronSettingsRow(
                                    icon = Icons.AutoMirrored.Outlined.Logout,
                                    title = "Déconnexion",
                                    subtitle = "Enregistrer puis fermer la session",
                                    showAlertDot = false,
                                    testTag = "settings_sign_out_row",
                                    onClick = { showSignOutDialog = true }
                                )
                            }
                            if (onDeleteAccount != null) {
                                HorizontalDivider(
                                    thickness = 0.8.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showDeleteAccountDialog = true }
                                        .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
                                        .testTag("settings_delete_account_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(sauge.missedContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = sauge.missed,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Supprimer le compte",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = sauge.missed
                                        )
                                        Text(
                                            text = "Effacer toutes vos données",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = sauge.missed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Snooze duration picker dialog
    if (showSnoozeDialog) {
        AlertDialog(
            onDismissRequest = { showSnoozeDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Durée du report", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column {
                    val options = listOf(5, 10, 15, 30)
                    options.forEachIndexed { idx, minutes ->
                        val selected = settings.snoozeMinutes == minutes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSnoozeChange(minutes)
                                    showSnoozeDialog = false
                                }
                                .padding(horizontal = 8.dp, vertical = 14.dp)
                                .testTag("snooze_option_$minutes"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$minutes minutes",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Sélectionné",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (idx < options.lastIndex) {
                            HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSnoozeDialog = false }) {
                    Text("Fermer", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }

    // Theme picker dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Thème", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column {
                    ThemeMode.entries.forEachIndexed { idx, mode ->
                        val selected = settings.themeMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onThemeChange(mode)
                                    showThemeDialog = false
                                }
                                .padding(horizontal = 8.dp, vertical = 14.dp)
                                .testTag("theme_option_${mode.name}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mode.labelFr,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Sélectionné",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (idx < ThemeMode.entries.lastIndex) {
                            HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Fermer", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }

    // Permissions status + test notification dialog
    if (showPermissionsDialog) {
        val sauge = LocalSaugeColors.current
        AlertDialog(
            onDismissRequest = { showPermissionsDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Autorisations", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onRequestNotifications)
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notifications", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = if (reliability.notificationsGranted) "Autorisées" else "À autoriser",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (reliability.notificationsGranted) MaterialTheme.colorScheme.primary else sauge.missed
                            )
                        }
                        Text(
                            text = if (reliability.notificationsGranted) "OK" else "Autoriser",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (reliability.notificationsGranted) MaterialTheme.colorScheme.primary else sauge.missed
                        )
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenExactAlarms)
                            .padding(vertical = 8.dp)
                            .testTag("reliability_alarm_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Alarmes exactes", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = if (reliability.exactAlarmsGranted) "Activées" else "À configurer",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (reliability.exactAlarmsGranted) MaterialTheme.colorScheme.primary else sauge.missed
                            )
                        }
                        Text(
                            text = if (reliability.exactAlarmsGranted) "OK" else "Régler",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (reliability.exactAlarmsGranted) MaterialTheme.colorScheme.primary else sauge.missed
                        )
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MonochromePillButton(
                        label = "Tester une notification",
                        icon = Icons.Outlined.NotificationsActive,
                        onClick = {
                            onTestNotification()
                            showPermissionsDialog = false
                        },
                        filled = false,
                        testTag = "settings_test_notification_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPermissionsDialog = false }) {
                    Text("Fermer", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }

    // Battery optimization helper dialog
    if (showBatteryDialog) {
        val sauge = LocalSaugeColors.current
        AlertDialog(
            onDismissRequest = { showBatteryDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Optimisation de batterie", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = if (reliability.batteryOptimizationIgnored) MaterialTheme.colorScheme.surfaceVariant
                        else sauge.missedContainer,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = if (reliability.batteryOptimizationIgnored) {
                                "Optimisation déjà désactivée — vos rappels ne seront pas bloqués."
                            } else {
                                "Désactivez la restriction batterie pour garantir la ponctualité des rappels."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (reliability.batteryOptimizationIgnored) MaterialTheme.colorScheme.primary
                            else sauge.missed,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    TipLine("Samsung", "Batterie → Limites en arrière-plan → ajoutez l'app dans « Jamais mises en veille ».")
                    TipLine("Xiaomi / Redmi", "Applications → Sauge → Économiseur → « Aucune restriction ».")
                    TipLine("Oppo / OnePlus", "Batterie → Sauge → Autoriser l'arrière-plan.")
                    TipLine("Huawei / Honor", "Batterie → Lancement d'application → Gérer manuellement.")
                    MonochromePillButton(
                        label = "Ouvrir les réglages batterie",
                        onClick = {
                            showBatteryDialog = false
                            onOpenBatterySettings()
                        },
                        filled = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatteryDialog = false }) {
                    Text("Fermer", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }

    if (showSignOutDialog && onSignOut != null) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Se déconnecter ?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    text = "Vos données seront synchronisées puis les rappels seront désactivés sur ce téléphone. Vous retrouverez tout en vous reconnectant.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text("Déconnexion")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Annuler", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (showDeleteAccountDialog && onDeleteAccount != null) {
        val sauge = LocalSaugeColors.current
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Supprimer le compte ?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = sauge.missed
                )
            },
            text = {
                Text(
                    text = "Votre compte, tous vos médicaments, vos horaires, votre historique et vos rappels locaux seront définitivement supprimés. Cette action est irréversible.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sauge.missed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text("Annuler", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun CheckboxSettingsRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val boxBg by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(160),
        label = "chk_bg"
    )
    val boxBorder by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        animationSpec = tween(160),
        label = "chk_border"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
            .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(boxBg)
                    .border(1.8.dp, boxBorder, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (checked) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun IconChevronSettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    showAlertDot: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(modifier = Modifier.size(48.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (showAlertDot) {
                AlertDot(
                    size = 9.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun TipLine(brand: String, tip: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = brand,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = tip,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
