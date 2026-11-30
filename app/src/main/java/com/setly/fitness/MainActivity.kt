package com.setly.fitness

import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.core.view.WindowCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.measurementHistoryMigration
import com.setly.fitness.data.settings.DataStoreSettingsRepository
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.feature.log.BackupViewModel
import com.setly.fitness.feature.log.RestTimerState
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutTimerNotifications
import com.setly.fitness.feature.log.openWorkoutTimerAction
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.feature.settings.SettingsViewModel
import com.setly.fitness.feature.settings.WelcomeDialog
import com.setly.fitness.ui.theme.SetlyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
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
        val app = application
        val database = WorkoutStore.database(app)
        val repository = LocalWorkoutRepository(database.workoutDao())
        val notifications = WorkoutTimerNotifications(this)
        if (savedInstanceState == null) timerOpenRequested =
            intent?.action == openWorkoutTimerAction
        lifecycleScope.launch {
            combine(repository.runningWorkoutTiming(), notificationRefresh) { timing, _ -> timing }
                .collect(notifications::update)
        }
        setContent {
            val preferences: SettingsViewModel = viewModel(factory = viewModelFactory {
                initializer { SettingsViewModel(DataStoreSettingsRepository(app)) }
            })
            val settings by preferences.settings.collectAsStateWithLifecycle()
            val saving by preferences.busy.collectAsStateWithLifecycle()
            val settingsError by preferences.error.collectAsStateWithLifecycle()
            val darkTheme = settings?.theme == AppTheme.DARK
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            SetlyTheme(darkTheme = darkTheme) {
                val model: WorkoutViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        WorkoutViewModel(
                            repository,
                            createSavedStateHandle(),
                            app
                        )
                    }
                })
                val backupModel: BackupViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        BackupViewModel(
                            repository,
                            WorkoutBackup(database, DataStoreSettingsRepository(app)),
                            model.operations
                        )
                    }
                })
                val current = settings
                if (current == null) {
                    Surface(Modifier.fillMaxSize()) {
                        Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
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
                    if (!current.onboardingComplete) WelcomeDialog(saving) { theme, units ->
                        preferences.save(
                            current.copy(
                                theme = theme,
                                unitSystem = units,
                                onboardingComplete = true
                            )
                        )
                    }
                }
                settingsError?.let { message ->
                    AlertDialog(
                        onDismissRequest = { if (current != null) preferences.clearError() },
                        title = { Text("Settings") }, text = { Text(message) },
                        confirmButton = {
                            TextButton(onClick = {
                                if (current == null) preferences.load() else preferences.clearError()
                            }) { Text(if (current == null) "Retry" else "OK") }
                        })
                }
            }
        }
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

internal object WorkoutStore {
    @Volatile
    private var instance: WorkoutDatabase? = null

    fun database(app: android.app.Application): WorkoutDatabase = instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(app, WorkoutDatabase::class.java, "setly.db")
            .addMigrations(measurementHistoryMigration)
            .build().also { instance = it }
    }
}
