package com.setly.fitness.feature.log

import com.setly.fitness.domain.WorkoutExportRow

internal fun writeWorkoutCsv(output: Appendable, rows: List<WorkoutExportRow>) {
    output.append("Date,Exercise,Category,Weight (kg),Reps,Distance (km),Duration (seconds),Completed,Set note,Workout comment\r\n")
    for (row in rows) {
        output.append(listOf(
            row.date,
            csvText(row.exercise),
            csvText(row.category),
            row.weightKg?.toString().orEmpty(),
            row.reps?.toString().orEmpty(),
            row.distanceKm?.toString().orEmpty(),
            row.seconds?.toString().orEmpty(),
            row.completed.toString(),
            csvText(row.setNote),
            csvText(row.workoutComment.orEmpty())
        ).joinToString(","))
        output.append("\r\n")
    }
}

private fun csvText(value: String): String {
    // Spreadsheet software may interpret a text cell as a formula after opening a CSV.
    val prefix = if (value.trimStart().firstOrNull() in setOf('=', '+', '-', '@')) "'" else ""
    return "\"${prefix}${value.replace("\"", "\"\"")}\""
}
