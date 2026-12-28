package com.setly.fitness.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.SettingsRepository
import com.setly.fitness.domain.settings.UnitSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

private val Context.setlyPreferences by preferencesDataStore(name = "setly_settings")

class DataStoreSettingsRepository(private val store: DataStore<Preferences>) : SettingsRepository {
    constructor(context: Context) : this(context.applicationContext.setlyPreferences)

    override val settings: Flow<AppSettings> = store.data.map(::decode)

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { preferences ->
            val updated = transform(decode(preferences))
            require(updated.weightIncrementKg.isFinite() && updated.weightIncrementKg > 0) {
                "Weight increment must be greater than zero"
            }
            preferences[theme] = updated.theme.name
            preferences[units] = updated.unitSystem.name
            preferences[onboarding] = updated.onboardingComplete
            preferences[completion] = updated.showCompletedSets
            preferences[awake] = updated.keepScreenOn
            preferences[increment] = updated.weightIncrementKg
            preferences[streakGoals] = updated.streakGoals.map { (date, goal) -> "$date=$goal" }.toSet()
            preferences[guides] = updated.dismissedGuides
            preferences[weekStart] = updated.firstDayOfWeek.name
            preferences[timerAutoStart] = updated.workoutTimerAutoStart
            preferences[timerAutoStop] = updated.workoutTimerAutoStop
            preferences[copyTime] = updated.copyWorkoutTime
            preferences[nextSet] = updated.autoSelectNextSet
            preferences[copyGroups] = updated.copyWorkoutGroups
            preferences[copyNotes] = updated.copySetNotes
            preferences[copyComment] = updated.copyWorkoutComment
            preferences[personalRecords] = updated.trackPersonalRecords
            preferences[hiddenMeasurementIds] = updated.hiddenMeasurementIds
            preferences[showHomeCategories] = updated.showHomeCategories
            preferences[showHomeCategoryColors] = updated.showHomeCategoryColors
            preferences[showHomeSetCounts] = updated.showHomeSetCounts
            preferences[skipEmptyWorkoutDays] = updated.skipEmptyWorkoutDays
            preferences[confirmExit] = updated.confirmExit
            val limit = updated.estimatedRepLimit
            if (limit == null) preferences.remove(estimatedRepLimit) else preferences[estimatedRepLimit] = limit
        }
    }

    private fun decode(preferences: Preferences) = AppSettings(
        theme = AppTheme.entries.find { it.name == preferences[theme] } ?: AppTheme.LIGHT,
        unitSystem = UnitSystem.entries.find { it.name == preferences[units] } ?: UnitSystem.METRIC,
        onboardingComplete = preferences[onboarding] ?: false,
        showCompletedSets = preferences[completion] ?: false,
        keepScreenOn = preferences[awake] ?: false,
        weightIncrementKg = preferences[increment]?.takeIf { it.isFinite() && it > 0 } ?: 2.5,
        streakGoals = preferences[streakGoals].orEmpty().associate {
            java.time.LocalDate.parse(it.substringBefore('=')) to it.substringAfter('=').toInt()
        },
        dismissedGuides = preferences[guides].orEmpty(),
        firstDayOfWeek = DayOfWeek.entries.firstOrNull { it.name == preferences[weekStart] } ?: AppSettings().firstDayOfWeek,
        workoutTimerAutoStart = preferences[timerAutoStart] ?: false,
        workoutTimerAutoStop = preferences[timerAutoStop] ?: false,
        copyWorkoutTime = preferences[copyTime] ?: false,
        autoSelectNextSet = preferences[nextSet] ?: false,
        copyWorkoutGroups = preferences[copyGroups] ?: true,
        copySetNotes = preferences[copyNotes] ?: false,
        copyWorkoutComment = preferences[copyComment] ?: false,
        trackPersonalRecords = preferences[personalRecords] ?: true,
        estimatedRepLimit = preferences[estimatedRepLimit]?.takeIf { it > 0 },
        hiddenMeasurementIds = preferences[hiddenMeasurementIds].orEmpty(),
        showHomeCategories = preferences[showHomeCategories] ?: true,
        showHomeCategoryColors = preferences[showHomeCategoryColors] ?: false,
        showHomeSetCounts = preferences[showHomeSetCounts] ?: false,
        skipEmptyWorkoutDays = preferences[skipEmptyWorkoutDays] ?: false,
        confirmExit = preferences[confirmExit] ?: false
    )

    private companion object {
        val theme = stringPreferencesKey("theme")
        val units = stringPreferencesKey("unit_system")
        val onboarding = booleanPreferencesKey("onboarding_complete")
        val completion = booleanPreferencesKey("show_completed_sets")
        val awake = booleanPreferencesKey("keep_screen_on")
        val streakGoals = stringSetPreferencesKey("weekly_streak_goals")
        val guides = stringSetPreferencesKey("dismissed_guides")
        val weekStart = stringPreferencesKey("first_day_of_week")
        val increment = doublePreferencesKey("weight_increment_kg")
        val timerAutoStart = booleanPreferencesKey("workout_timer_auto_start")
        val timerAutoStop = booleanPreferencesKey("workout_timer_auto_stop")
        val copyTime = booleanPreferencesKey("copy_workout_time")
        val nextSet = booleanPreferencesKey("auto_select_next_set")
        val copyGroups = booleanPreferencesKey("copy_workout_groups")
        val copyNotes = booleanPreferencesKey("copy_set_notes")
        val copyComment = booleanPreferencesKey("copy_workout_comment")
        val personalRecords = booleanPreferencesKey("track_personal_records")
        val estimatedRepLimit = intPreferencesKey("estimated_rep_limit")
        val hiddenMeasurementIds = stringSetPreferencesKey("hidden_measurement_ids")
        val showHomeCategories = booleanPreferencesKey("show_home_categories")
        val showHomeCategoryColors = booleanPreferencesKey("show_home_category_colors")
        val showHomeSetCounts = booleanPreferencesKey("show_home_set_counts")
        val skipEmptyWorkoutDays = booleanPreferencesKey("skip_empty_workout_days")
        val confirmExit = booleanPreferencesKey("confirm_exit")
    }
}
