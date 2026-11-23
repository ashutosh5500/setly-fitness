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
    val keepScreenOn: Boolean
) {
    fun applyTo(settings: AppSettings): AppSettings = settings.copy(
        unitSystem = units,
        firstDayOfWeek = weekStart ?: settings.firstDayOfWeek,
        theme = theme ?: settings.theme,
        showCompletedSets = showCompletedSets,
        keepScreenOn = keepScreenOn
    )
}

internal fun readFitNotesPreferences(db: SQLiteDatabase): FitNotesPreferences? {
    val columns = db.rawQuery("PRAGMA table_info(settings)", null).use { cursor ->
        buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
    }
    val expected = setOf("_id", "metric", "first_day_of_week", "app_theme_id", "mark_sets_complete", "keep_screen_on")
    if (!columns.containsAll(expected)) return null
    return db.rawQuery(
        "SELECT metric, first_day_of_week, app_theme_id, mark_sets_complete, keep_screen_on FROM settings ORDER BY _id LIMIT 1",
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
            keepScreenOn = cursor.getInt(4) == 1
        )
    }
}
