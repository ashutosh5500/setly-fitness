package com.setly.fitness.data

import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem
import org.json.JSONObject
import java.time.DayOfWeek

internal fun AppSettings.toBackupJson(): JSONObject = JSONObject()
    .put("theme", theme.name)
    .put("unitSystem", unitSystem.name)
    .put("showCompletedSets", showCompletedSets)
    .put("keepScreenOn", keepScreenOn)
    .put("weightIncrementKg", weightIncrementKg)
    .put("firstDayOfWeek", firstDayOfWeek.name)
    .put("workoutTimerAutoStart", workoutTimerAutoStart)
    .put("workoutTimerAutoStop", workoutTimerAutoStop)
    .put("autoSelectNextSet", autoSelectNextSet)
    .put("trackPersonalRecords", trackPersonalRecords)
    .put("copyWorkoutTime", copyWorkoutTime)
    .put("copyWorkoutGroups", copyWorkoutGroups)
    .put("copySetNotes", copySetNotes)
    .put("copyWorkoutComment", copyWorkoutComment)

internal fun JSONObject.toBackupSettings(): AppSettings {
    val defaults = AppSettings()
    val increment = optDouble("weightIncrementKg", defaults.weightIncrementKg)
    require(increment.isFinite() && increment > 0) { "The backup has an invalid weight increment." }
    return AppSettings(
        theme = AppTheme.valueOf(optString("theme", defaults.theme.name)),
        unitSystem = UnitSystem.valueOf(optString("unitSystem", defaults.unitSystem.name)),
        showCompletedSets = optBoolean("showCompletedSets", defaults.showCompletedSets),
        keepScreenOn = optBoolean("keepScreenOn", defaults.keepScreenOn),
        weightIncrementKg = increment,
        firstDayOfWeek = DayOfWeek.valueOf(optString("firstDayOfWeek", defaults.firstDayOfWeek.name)),
        workoutTimerAutoStart = optBoolean("workoutTimerAutoStart", defaults.workoutTimerAutoStart),
        workoutTimerAutoStop = optBoolean("workoutTimerAutoStop", defaults.workoutTimerAutoStop),
        autoSelectNextSet = optBoolean("autoSelectNextSet", defaults.autoSelectNextSet),
        trackPersonalRecords = optBoolean("trackPersonalRecords", defaults.trackPersonalRecords),
        copyWorkoutTime = optBoolean("copyWorkoutTime", defaults.copyWorkoutTime),
        copyWorkoutGroups = optBoolean("copyWorkoutGroups", defaults.copyWorkoutGroups),
        copySetNotes = optBoolean("copySetNotes", defaults.copySetNotes),
        copyWorkoutComment = optBoolean("copyWorkoutComment", defaults.copyWorkoutComment)
    )
}
