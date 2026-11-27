package com.setly.fitness.data

import android.database.sqlite.SQLiteDatabase
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem
import java.time.DayOfWeek

internal data class FitNotesPreferences(
    val units: UnitSystem,
    val weekStart: DayOfWeek?,
    val theme: AppTheme?,
    val showCompletedSets: Boolean,
    val keepScreenOn: Boolean,
    val workoutTimerAutoStart: Boolean? = null,
    val workoutTimerAutoStop: Boolean? = null
) {
    fun applyTo(settings: AppSettings): AppSettings = settings.copy(
        unitSystem = units,
        firstDayOfWeek = weekStart ?: settings.firstDayOfWeek,
        theme = theme ?: settings.theme,
        showCompletedSets = showCompletedSets,
        keepScreenOn = keepScreenOn,
        workoutTimerAutoStart = workoutTimerAutoStart ?: settings.workoutTimerAutoStart,
        workoutTimerAutoStop = workoutTimerAutoStop ?: settings.workoutTimerAutoStop
    )
}

internal fun readFitNotesPreferences(db: SQLiteDatabase): FitNotesPreferences? {
    val columns = db.rawQuery("PRAGMA table_info(settings)", null).use { cursor ->
        buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
    }
    val expected = setOf("_id", "metric", "first_day_of_week", "app_theme_id", "mark_sets_complete", "keep_screen_on")
    if (!columns.containsAll(expected)) return null
    val optional = listOf("workout_timer_auto_start_enabled", "workout_timer_auto_stop_enabled")
        .joinToString { if (it in columns) it else "NULL" }
    return db.rawQuery(
        "SELECT metric, first_day_of_week, app_theme_id, mark_sets_complete, keep_screen_on, $optional FROM settings ORDER BY _id LIMIT 1",
        null
    ).use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        FitNotesPreferences(
            units = when (cursor.getInt(0)) {
                0 -> UnitSystem.IMPERIAL
                1 -> UnitSystem.METRIC
                else -> return@use null
            },
            weekStart = cursor.getInt(1).takeIf { it in 1..7 }?.let { DayOfWeek.SUNDAY.plus(it.toLong() - 1) },
            theme = when (cursor.getInt(2)) {
                0 -> AppTheme.LIGHT
                1 -> AppTheme.DARK
                else -> null
            },
            showCompletedSets = cursor.getInt(3) == 1,
            keepScreenOn = cursor.getInt(4) == 1,
            workoutTimerAutoStart = if (cursor.isNull(5)) null else cursor.getInt(5) == 1,
            workoutTimerAutoStop = if (cursor.isNull(6)) null else cursor.getInt(6) == 1
        )
    }
}
