package com.setly.fitness.di

import android.content.Context
import androidx.room.Room
import com.setly.fitness.data.LocalWorkoutRepository
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.WorkoutDatabase
import com.setly.fitness.data.measurementHistoryMigration
import com.setly.fitness.data.settings.DataStoreSettingsRepository
import com.setly.fitness.domain.WorkoutRepository
import com.setly.fitness.domain.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object StorageModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): WorkoutDatabase =
        Room.databaseBuilder(context, WorkoutDatabase::class.java, "setly.db")
            .addMigrations(measurementHistoryMigration)
            .build()

    @Provides
    @Singleton
    fun workoutRepository(database: WorkoutDatabase): WorkoutRepository =
        LocalWorkoutRepository(database.workoutDao())

    @Provides
    @Singleton
    fun settingsRepository(@ApplicationContext context: Context): SettingsRepository =
        DataStoreSettingsRepository(context)

    @Provides
    @Singleton
    fun workoutBackup(database: WorkoutDatabase, settings: SettingsRepository): WorkoutBackup =
        WorkoutBackup(database, settings)
}
