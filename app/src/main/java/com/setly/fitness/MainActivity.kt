package com.setly.fitness

import android.os.Bundle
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
import androidx.core.view.WindowCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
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
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.feature.settings.SettingsViewModel
import com.setly.fitness.feature.settings.WelcomeDialog
import com.setly.fitness.ui.theme.SetlyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application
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
                        val database = WorkoutStore.database(app)
                        WorkoutViewModel(LocalWorkoutRepository(database.workoutDao()), createSavedStateHandle(), WorkoutBackup(database))
                    }
                })
                val current = settings
                if (current == null) {
                    Surface(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                } else {
                    WorkoutScreen(model, current, saving, preferences::save)
                    if (!current.onboardingComplete) WelcomeDialog(saving) { theme, units ->
                        preferences.save(current.copy(theme = theme, unitSystem = units, onboardingComplete = true))
                    }
                }
                settingsError?.let { message ->
                    AlertDialog(onDismissRequest = { if (current != null) preferences.clearError() },
                        title = { Text("Settings") }, text = { Text(message) },
                        confirmButton = { TextButton(onClick = {
                            if (current == null) preferences.load() else preferences.clearError()
                        }) { Text(if (current == null) "Retry" else "OK") } })
                }
            }
        }
    }
}

private object WorkoutStore {
    @Volatile private var instance: WorkoutDatabase? = null

    fun database(app: android.app.Application): WorkoutDatabase = instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(app, WorkoutDatabase::class.java, "setly.db")
            .addMigrations(measurementHistoryMigration)
            .build().also { instance = it }
    }
}
