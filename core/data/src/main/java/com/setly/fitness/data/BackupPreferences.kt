package com.setly.fitness.data

import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek

internal fun AppSettings.toBackupJson(): JSONObject = JSONObject()
    .put("theme", theme.name)
    .put("unitSystem", unitSystem.name)
    .put("showCompletedSets", showCompletedSets)
    .put("keepScreenOn", keepScreenOn)
    .put("weightIncrementKg", weightIncrementKg)
    .put("streakGoals", JSONObject().apply {
        streakGoals.toSortedMap().forEach { (date, goal) -> put(date.toString(), goal) }
    })
    .put("firstDayOfWeek", firstDayOfWeek.name)
    .put("workoutTimerAutoStart", workoutTimerAutoStart)
    .put("workoutTimerAutoStop", workoutTimerAutoStop)
    .put("autoSelectNextSet", autoSelectNextSet)
    .put("trackPersonalRecords", trackPersonalRecords)
    .put("estimatedRepLimit", estimatedRepLimit ?: JSONObject.NULL)
    .put("hiddenMeasurementIds", JSONArray(hiddenMeasurementIds.sorted()))
    .put("showHomeCategories", showHomeCategories)
    .put("showHomeCategoryColors", showHomeCategoryColors)
    .put("showHomeSetCounts", showHomeSetCounts)
    .put("skipEmptyWorkoutDays", skipEmptyWorkoutDays)
    .put("confirmExit", confirmExit)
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
        streakGoals = optJSONObject("streakGoals")?.let { goals ->
            goals.keys().asSequence().associate { key ->
                java.time.LocalDate.parse(key) to goals.getInt(key).also { require(it in 2..6) }
            }
        }.orEmpty(),
        firstDayOfWeek = DayOfWeek.valueOf(optString("firstDayOfWeek", defaults.firstDayOfWeek.name)),
        workoutTimerAutoStart = optBoolean("workoutTimerAutoStart", defaults.workoutTimerAutoStart),
        workoutTimerAutoStop = optBoolean("workoutTimerAutoStop", defaults.workoutTimerAutoStop),
        autoSelectNextSet = optBoolean("autoSelectNextSet", defaults.autoSelectNextSet),
        trackPersonalRecords = optBoolean("trackPersonalRecords", defaults.trackPersonalRecords),
        estimatedRepLimit = optInt("estimatedRepLimit").takeIf { it > 0 },
        hiddenMeasurementIds = optJSONArray("hiddenMeasurementIds")?.let { ids ->
            (0 until ids.length()).mapNotNull { (ids.opt(it) as? String)?.takeIf(String::isNotBlank) }.toSet()
        }.orEmpty(),
        showHomeCategories = optBoolean("showHomeCategories", defaults.showHomeCategories),
        showHomeCategoryColors = optBoolean("showHomeCategoryColors", defaults.showHomeCategoryColors),
        showHomeSetCounts = optBoolean("showHomeSetCounts", defaults.showHomeSetCounts),
        skipEmptyWorkoutDays = optBoolean("skipEmptyWorkoutDays", defaults.skipEmptyWorkoutDays),
        confirmExit = optBoolean("confirmExit", defaults.confirmExit),
        copyWorkoutTime = optBoolean("copyWorkoutTime", defaults.copyWorkoutTime),
        copyWorkoutGroups = optBoolean("copyWorkoutGroups", defaults.copyWorkoutGroups),
        copySetNotes = optBoolean("copySetNotes", defaults.copySetNotes),
        copyWorkoutComment = optBoolean("copyWorkoutComment", defaults.copyWorkoutComment)
    )
}
