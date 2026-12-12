package com.setly.fitness

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.setly.fitness.domain.WorkoutRepository
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.feature.log.BackupViewModel
import com.setly.fitness.feature.log.RestTimerState
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutTimerNotifications
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.feature.log.openWorkoutTimerAction
import com.setly.fitness.feature.settings.SettingsViewModel
import com.setly.fitness.feature.settings.WelcomeScreen
import com.setly.fitness.ui.theme.SetlyTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var repository: WorkoutRepository

    private val preferences: SettingsViewModel by viewModels()
    private val model: WorkoutViewModel by viewModels()
    private val backupModel: BackupViewModel by viewModels()

    private lateinit var playUpdatePrompt: PlayUpdatePrompt
    private var timerOpenRequested by mutableStateOf(false)
    private val notificationRefresh = MutableStateFlow(0)
    private val timerPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationRefresh.update { it + 1 }
            if (granted) RestTimerState.refreshNotification(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        playUpdatePrompt = PlayUpdatePrompt(this, savedInstanceState?.getBundle("playUpdatePrompt"))
        lifecycle.addObserver(playUpdatePrompt)
        val notifications = WorkoutTimerNotifications(this)
        if (savedInstanceState == null) timerOpenRequested =
            intent?.action == openWorkoutTimerAction
        lifecycleScope.launch {
            combine(repository.runningWorkoutTiming(), notificationRefresh) { timing, _ -> timing }
                .collect(notifications::update)
        }
        setContent {
            val settings by preferences.settings.collectAsStateWithLifecycle()
            val saving by preferences.busy.collectAsStateWithLifecycle()
            val settingsError by preferences.error.collectAsStateWithLifecycle()
            val darkTheme = settings?.onboardingComplete == false || settings?.theme == AppTheme.DARK
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            SetlyTheme(darkTheme = darkTheme) {
                val current = settings
                if (current == null) {
                    Surface(Modifier.fillMaxSize()) {
                        Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
                    }
                } else if (!current.onboardingComplete) {
                    WelcomeScreen(saving) { theme, units ->
                        preferences.save(
                            current.copy(
                                theme = theme,
                                unitSystem = units,
                                onboardingComplete = true
                            )
                        )
                    }
                } else {
                    WorkoutScreen(
                        model, current, saving, preferences::save,
                        timerOpenRequested = timerOpenRequested,
                        onTimerOpened = { timerOpenRequested = false },
                        onTimerNotificationsRequested = {
                            notifications.requestPermission(
                                timerPermission
                            )
                        },
                        onRestNotificationsRequested = {
                            notifications.requestPermission(
                                timerPermission,
                                rest = true
                            )
                        },
                        onExit = { finish() },
                        backupModel = backupModel
                    )

                }
                if (current?.onboardingComplete == true && settingsError == null) playUpdatePrompt.Dialog()
                settingsError?.let { message ->
                    AlertDialog(
                        onDismissRequest = { if (current != null) preferences.clearError() },
                        title = { Text(stringResource(R.string.settings_title)) },
                        text = { Text(message) },
                        confirmButton = {
                            TextButton(onClick = {
                                if (current == null) preferences.load() else preferences.clearError()
                            }) { Text(stringResource(if (current == null) R.string.action_retry else R.string.action_ok)) }
                        })
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBundle("playUpdatePrompt", playUpdatePrompt.saveState())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == openWorkoutTimerAction) timerOpenRequested = true
    }

    override fun onResume() {
        super.onResume()
        notificationRefresh.update { it + 1 }
    }
}
