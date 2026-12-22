package com.example.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.entity.MedicationEntity
import com.example.data.model.AppSettings
import com.example.data.model.MealInstruction

data class ActiveDoseNotification(
    val notificationId: Int,
    val medicationId: Long,
    val dateIso: String,
    val timeString: String
)

object NotificationHelper {

    const val CHANNEL_SV = "sauge_reminders_sound_vibrate"
    const val CHANNEL_S = "sauge_reminders_sound"
    const val CHANNEL_V = "sauge_reminders_vibrate"
    const val CHANNEL_SILENT = "sauge_reminders_silent"
    const val CHANNEL_GROUP_SUMMARY = "sauge_reminders_group_summary"

    const val EXTRA_MED_ID = "extra_med_id"
    const val EXTRA_MED_NAME = "extra_med_name"
    const val EXTRA_DOSE_LABEL = "extra_dose_label"
    const val EXTRA_DATE_ISO = "extra_date_iso"
    const val EXTRA_TIME = "extra_time"
    const val EXTRA_NUDGE_COUNT = "extra_nudge_count"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_IS_TEST = "extra_is_test"

    // Extras used when user taps "Je ne le prends pas" in a notification to open confirmation dialog
    const val EXTRA_CONFIRM_SKIP_MED_ID = "extra_confirm_skip_med_id"
    const val EXTRA_CONFIRM_SKIP_MED_NAME = "extra_confirm_skip_med_name"
    const val EXTRA_CONFIRM_SKIP_DOSE_LABEL = "extra_confirm_skip_dose_label"
    const val EXTRA_CONFIRM_SKIP_DATE_ISO = "extra_confirm_skip_date_iso"
    const val EXTRA_CONFIRM_SKIP_TIME = "extra_confirm_skip_time"

    const val TEST_NOTIFICATION_ID = 900_999

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val desc = context.getString(R.string.notif_channel_desc)
        val defaultSoundUri = runCatching {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }.getOrNull()
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val vibrationPattern = longArrayOf(0, 260, 140, 260)

        val sv = NotificationChannel(
            CHANNEL_SV,
            context.getString(R.string.notif_channel_sv_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = desc
            setSound(defaultSoundUri, audioAttrs)
            enableVibration(true)
            this.vibrationPattern = vibrationPattern
            enableLights(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        val s = NotificationChannel(
            CHANNEL_S,
            context.getString(R.string.notif_channel_s_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = desc
            setSound(defaultSoundUri, audioAttrs)
            enableVibration(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        val v = NotificationChannel(
            CHANNEL_V,
            context.getString(R.string.notif_channel_v_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = desc
            setSound(null, null)
            enableVibration(true)
            this.vibrationPattern = vibrationPattern
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        val silent = NotificationChannel(
            CHANNEL_SILENT,
            context.getString(R.string.notif_channel_silent_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = desc
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        val groupSummary = NotificationChannel(
            CHANNEL_GROUP_SUMMARY,
            context.getString(R.string.notif_channel_group_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = desc
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        runCatching {
            manager.createNotificationChannels(listOf(sv, s, v, silent, groupSummary))
        }
    }

    fun channelIdFor(settings: AppSettings): String {
        return when {
            settings.soundEnabled && settings.vibrationEnabled -> CHANNEL_SV
            settings.soundEnabled && !settings.vibrationEnabled -> CHANNEL_S
            !settings.soundEnabled && settings.vibrationEnabled -> CHANNEL_V
            else -> CHANNEL_SILENT
        }
    }

    fun notificationIdFor(medicationId: Long, dateIso: String, timeString: String): Int {
        return ("${medicationId}_${dateIso}_${timeString}").hashCode() and 0x3FFFFFFF
    }

    fun groupKeyFor(dateIso: String, timeString: String): String {
        return "sauge_dose_group_${dateIso}_${timeString}"
    }

    fun groupSummaryNotificationId(dateIso: String, timeString: String): Int {
        return 0x70000000 or (groupKeyFor(dateIso, timeString).hashCode() and 0x0FFFFFFF)
    }

    fun formatDoseAmount(medication: MedicationEntity): String {
        val qtyText = medication.form.formatQuantity(medication.quantity)
        return if (medication.dosage.isNotBlank()) {
            "$qtyText, ${medication.dosage.trim()}"
        } else {
            qtyText
        }
    }

    /**
     * Builds the notification message for the initial reminder and rotated 5-minute nudges.
     * Never suggests catching up or doubling a dose.
     */
    fun buildReminderMessage(medication: MedicationEntity, nudgeCount: Int): String {
        val dose = formatDoseAmount(medication)
        return when {
            nudgeCount <= 0 -> "C'est l'heure de prendre ${medication.name}, $dose"
            nudgeCount % 2 == 1 -> "Vous n'avez pas encore pris ${medication.name}"
            else -> "Rappel : ${medication.name} vous attend"
        }
    }

    fun showDoseNotification(
        context: Context,
        medication: MedicationEntity,
        dateIso: String,
        timeString: String,
        settings: AppSettings,
        nudgeCount: Int = 0,
        isTest: Boolean = false
    ) {
        if (!canPostNotifications(context)) return
        createChannels(context)

        val notifId = if (isTest) TEST_NOTIFICATION_ID else notificationIdFor(medication.id, dateIso, timeString)
        val channelId = channelIdFor(settings)
        val groupKey = groupKeyFor(dateIso, timeString)
        val doseLabel = formatDoseAmount(medication)
        val message = buildReminderMessage(medication, nudgeCount)
        val mealText = if (medication.mealInstruction != MealInstruction.NONE) {
            medication.mealInstruction.labelFr
        } else {
            ""
        }
        val bigText = if (mealText.isNotBlank()) "$message\n$mealText" else message

        val title = when {
            isTest -> "Test de rappel · ${medication.name}"
            nudgeCount <= 0 -> "${medication.name} · $timeString"
            else -> "Rappel · ${medication.name} ($timeString)"
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val metadata = Bundle().apply {
            putLong(EXTRA_MED_ID, medication.id)
            putString(EXTRA_MED_NAME, medication.name)
            putString(EXTRA_DOSE_LABEL, doseLabel)
            putString(EXTRA_DATE_ISO, dateIso)
            putString(EXTRA_TIME, timeString)
            putInt(EXTRA_NUDGE_COUNT, nudgeCount)
            putBoolean(EXTRA_IS_TEST, isTest)
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_pill)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(contentIntent)
            .setExtras(metadata)
            .setAutoCancel(isTest)
            .setOnlyAlertOnce(false) // Re-alert with sound & vibration on each 5-min nudge
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(
                if (settings.soundEnabled || settings.vibrationEnabled) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setColor(0xFF3E7B52.toInt())

        if (!isTest) {
            builder
                .setGroup(groupKey)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (settings.soundEnabled) {
                builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            }
            if (settings.vibrationEnabled) {
                builder.setVibrate(longArrayOf(0, 260, 140, 260))
            }
        }

        if (!isTest) {
            val actionKeyHash = ("${medication.id}_${dateIso}_${timeString}").hashCode() and 0x0FFFFFFF
            val takenPI = buildActionPendingIntent(
                context = context,
                requestCode = 0x50000000 or actionKeyHash,
                action = ActionReceiver.ACTION_TAKEN,
                medicationId = medication.id,
                dateIso = dateIso,
                timeString = timeString,
                notificationId = notifId
            )
            val skipConfirmIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_CONFIRM_SKIP_MED_ID, medication.id)
                putExtra(EXTRA_CONFIRM_SKIP_MED_NAME, medication.name)
                putExtra(EXTRA_CONFIRM_SKIP_DOSE_LABEL, doseLabel)
                putExtra(EXTRA_CONFIRM_SKIP_DATE_ISO, dateIso)
                putExtra(EXTRA_CONFIRM_SKIP_TIME, timeString)
            }
            val skipConfirmPI = PendingIntent.getActivity(
                context,
                0x60000000 or actionKeyHash,
                skipConfirmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder.addAction(0, context.getString(R.string.notif_action_taken), takenPI)
            builder.addAction(0, context.getString(R.string.notif_action_skip), skipConfirmPI)
        } else {
            val dismissPI = buildActionPendingIntent(
                context = context,
                requestCode = 900_998,
                action = ActionReceiver.ACTION_DISMISS_TEST,
                medicationId = -1L,
                dateIso = dateIso,
                timeString = timeString,
                notificationId = notifId
            )
            builder.addAction(0, context.getString(R.string.notif_action_taken), dismissPI)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
            if (!isTest) {
                updateGroupSummary(context, dateIso, timeString)
            }
        }
    }

    /**
     * Groups multiple medications scheduled at the same date & time under a single summary header,
     * keeping each medication individually actionable.
     */
    fun updateGroupSummary(
        context: Context,
        dateIso: String,
        timeString: String,
        excludingNotificationId: Int? = null
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val groupKey = groupKeyFor(dateIso, timeString)
        val summaryId = groupSummaryNotificationId(dateIso, timeString)

        val children = manager.activeNotifications.filter { sbn ->
            val n = sbn.notification
            val isSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            !isSummary &&
                sbn.id != excludingNotificationId &&
                n.group == groupKey &&
                !n.extras.getBoolean(EXTRA_IS_TEST, false)
        }

        if (children.size < 2) {
            manager.cancel(summaryId)
            return
        }

        val medNames = children.mapNotNull { it.notification.extras.getString(EXTRA_MED_NAME) }
            .distinct()
        val lines = children.mapNotNull { sbn ->
            val name = sbn.notification.extras.getString(EXTRA_MED_NAME) ?: return@mapNotNull null
            val dose = sbn.notification.extras.getString(EXTRA_DOSE_LABEL).orEmpty()
            if (dose.isNotBlank()) "$name · $dose" else name
        }

        val title = "${children.size} médicaments à prendre · $timeString"
        val summaryText = medNames.joinToString(", ")

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            summaryId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val inboxStyle = NotificationCompat.InboxStyle().setBigContentTitle(title)
        lines.forEach { inboxStyle.addLine(it) }

        val summaryNotification = NotificationCompat.Builder(context, CHANNEL_GROUP_SUMMARY)
            .setSmallIcon(R.drawable.ic_notification_pill)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setStyle(inboxStyle)
            .setContentIntent(contentIntent)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(0xFF3E7B52.toInt())
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(summaryId, summaryNotification)
        }
    }

    /**
     * Cancels a dose notification and refreshes (or removes) its same-time group summary.
     */
    fun cancelDoseNotification(
        context: Context,
        medicationId: Long,
        dateIso: String,
        timeString: String
    ) {
        val notifId = notificationIdFor(medicationId, dateIso, timeString)
        NotificationManagerCompat.from(context).cancel(notifId)
        updateGroupSummary(context, dateIso, timeString, excludingNotificationId = notifId)
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    /**
     * Finds all currently posted notifications belonging to [medicationId].
     */
    fun findActiveNotificationsForMedication(
        context: Context,
        medicationId: Long
    ): List<ActiveDoseNotification> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return emptyList()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return emptyList()
        return manager.activeNotifications.mapNotNull { sbn ->
            val n = sbn.notification
            val isSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            if (isSummary || n.extras.getBoolean(EXTRA_IS_TEST, false)) return@mapNotNull null
            val medId = n.extras.getLong(EXTRA_MED_ID, -1L)
            if (medId != medicationId) return@mapNotNull null
            val dateIso = n.extras.getString(EXTRA_DATE_ISO) ?: return@mapNotNull null
            val time = n.extras.getString(EXTRA_TIME) ?: return@mapNotNull null
            ActiveDoseNotification(
                notificationId = sbn.id,
                medicationId = medId,
                dateIso = dateIso,
                timeString = time
            )
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    private fun buildActionPendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        medicationId: Long,
        dateIso: String,
        timeString: String,
        notificationId: Int
    ): PendingIntent {
        val intent = Intent(context, ActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_MED_ID, medicationId)
            putExtra(EXTRA_DATE_ISO, dateIso)
            putExtra(EXTRA_TIME, timeString)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
