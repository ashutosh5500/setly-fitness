package com.setly.fitness.feature.log

import com.setly.fitness.data.FitNotesImport

internal fun fitNotesImportSummary(preview: FitNotesImport): String {
    val backup = (preview as? FitNotesImport.Backup)?.data
    val sets = (preview as? FitNotesImport.Workouts)?.rows ?: backup?.sets.orEmpty()
    val measurements = (preview as? FitNotesImport.Measurements)?.rows ?: backup?.measurements.orEmpty()
    val comments = backup?.workoutComments.orEmpty()
    val goals = backup?.measurementGoals.orEmpty()
    val counts = buildList {
        if (sets.isNotEmpty()) add("${sets.size} workout ${if (sets.size == 1) "set" else "sets"}")
        if (measurements.isNotEmpty()) {
            add("${measurements.size} measurement ${if (measurements.size == 1) "entry" else "entries"}")
        }
        if (comments.isNotEmpty()) {
            add("${comments.size} workout ${if (comments.size == 1) "comment" else "comments"}")
        }
        if (goals.isNotEmpty()) add("${goals.size} measurement ${if (goals.size == 1) "goal" else "goals"}")
        val exerciseGoalCount = backup?.exerciseGoals.orEmpty().size
        if (exerciseGoalCount > 0) add("$exerciseGoalCount exercise ${if (exerciseGoalCount == 1) "goal" else "goals"}")
        val savedFilterCount = backup?.repMaxFavourites.orEmpty().size
        if (savedFilterCount > 0) add("$savedFilterCount rep-max ${if (savedFilterCount == 1) "favourite" else "favourites"}")
        val groupCount = backup?.workoutGroups.orEmpty().size
        if (groupCount > 0) add("$groupCount workout ${if (groupCount == 1) "group" else "groups"}")
        val timingCount = backup?.workoutTimings.orEmpty().size
        if (timingCount > 0) add("$timingCount workout ${if (timingCount == 1) "time" else "times"}")
        val routineCount = backup?.routines.orEmpty().size
        if (routineCount > 0) add("$routineCount ${if (routineCount == 1) "routine" else "routines"}")
    }.joinToString(", ")
    val dates = sets.asSequence().map { it.set.date } + measurements.asSequence().map { it.date } +
        comments.keys.asSequence() + backup?.workoutTimings.orEmpty().asSequence().map { it.date } +
        backup?.workoutGroups.orEmpty().asSequence().map { it.group.date }
    val first = dates.minOrNull()
    val last = dates.maxOrNull()
    return when {
        first == null -> counts
        first == last -> "$counts on $first"
        else -> "$counts from $first to $last"
    }
}
