package com.setly.fitness.feature.log

import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.UnitSystem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun workoutShareText(
    date: LocalDate,
    sets: List<WorkoutSet>,
    exercises: List<Exercise>,
    units: UnitSystem
): String {
    val byId = exercises.associateBy { it.id }
    val dateLabel = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    return buildString {
        appendLine("Workout · $dateLabel")
        for ((id, exerciseSets) in sets.filter { it.date == date }.groupBy { it.exerciseId }) {
            val exercise = byId[id] ?: continue
            appendLine()
            appendLine(exercise.name)
            exerciseSets.forEachIndexed { index, set ->
                append("${index + 1}. ${setDescription(exercise, set, units)}")
                if (!set.completed) append(" (incomplete)")
                appendLine()
            }
        }
    }.trimEnd()
}
