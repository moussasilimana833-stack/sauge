package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.NotificationHelper
import com.example.data.model.ThemeMode
import com.example.ui.AppRoot
import com.example.ui.state.MainViewModel
import com.example.ui.theme.SaugeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Ensure status bar and navigation bar icons stay crisp in both light & dark modes
            LaunchedEffect(darkTheme) {
                val style = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            SaugeTheme(themeMode = settings.themeMode) {
                AppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val medId = intent.getLongExtra(NotificationHelper.EXTRA_CONFIRM_SKIP_MED_ID, -1L)
        if (medId <= 0L) return
        val dateIso = intent.getStringExtra(NotificationHelper.EXTRA_CONFIRM_SKIP_DATE_ISO) ?: return
        val timeString = intent.getStringExtra(NotificationHelper.EXTRA_CONFIRM_SKIP_TIME) ?: return
        val medName = intent.getStringExtra(NotificationHelper.EXTRA_CONFIRM_SKIP_MED_NAME).orEmpty()
        val doseLabel = intent.getStringExtra(NotificationHelper.EXTRA_CONFIRM_SKIP_DOSE_LABEL).orEmpty()

        // Consume extras so configuration changes don't re-open the dialog
        intent.removeExtra(NotificationHelper.EXTRA_CONFIRM_SKIP_MED_ID)

        viewModel.requestSkipConfirmationFromNotification(
            medicationId = medId,
            medicationName = medName,
            doseLabel = doseLabel,
            dateIso = dateIso,
            timeString = timeString
        )
    }
}
