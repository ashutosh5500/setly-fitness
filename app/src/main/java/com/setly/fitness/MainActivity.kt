package com.setly.fitness

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.feature.log.WorkoutScreen
import com.setly.fitness.feature.log.WorkoutViewModel
import com.setly.fitness.ui.theme.SetlyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = applicationContext
        setContent {
            SetlyTheme {
                val model: WorkoutViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        val repository = (app as android.app.Application).let {
                            WorkoutStore.repository(it)
                        }
                        WorkoutViewModel(repository, createSavedStateHandle())
                    }
                })
                WorkoutScreen(model)
            }
        }
    }
}

private object WorkoutStore {
    @Volatile private var instance: LocalWorkoutRepository? = null
    fun repository(app: android.app.Application): LocalWorkoutRepository = instance ?: synchronized(this) {
        instance ?: LocalWorkoutRepository(
            Room.databaseBuilder(app, WorkoutDatabase::class.java, "setly.db").build().workoutDao()
        ).also { instance = it }
    }
}
