package com.setly.fitness.domain.settings

import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek

enum class AppTheme { LIGHT, DARK }
enum class UnitSystem { METRIC, IMPERIAL }

/** Stored independently of workout data: changing display settings never rewrites recorded values. */
data class AppSettings(
    val theme: AppTheme = AppTheme.LIGHT,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val onboardingComplete: Boolean = false,
    val showCompletedSets: Boolean = false,
    val keepScreenOn: Boolean = false,
    val weightIncrementKg: Double = 2.5,
    val dismissedGuides: Set<String> = emptySet(),
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val workoutTimerAutoStart: Boolean = false,
    val workoutTimerAutoStop: Boolean = false,
    val copyWorkoutTime: Boolean = false,
    val autoSelectNextSet: Boolean = false,
    val copyWorkoutGroups: Boolean = true,
    val copySetNotes: Boolean = false,
    val copyWorkoutComment: Boolean = false,
    val trackPersonalRecords: Boolean = true,
    val estimatedRepLimit: Int? = null,
    val hiddenMeasurementIds: Set<String> = emptySet(),
    val showHomeCategories: Boolean = true,
    val showHomeCategoryColors: Boolean = false,
    val showHomeSetCounts: Boolean = false,
    val skipEmptyWorkoutDays: Boolean = false,
    val confirmExit: Boolean = false,
    val streakGoals: Map<java.time.LocalDate, Int> = emptyMap()
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
