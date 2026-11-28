package com.setly.fitness.feature.log

import com.setly.fitness.domain.WorkoutExportRow
import com.setly.fitness.domain.MeasurementExportRow
import com.setly.fitness.domain.setlyWorkoutCsvColumns
import com.setly.fitness.domain.setlyMeasurementCsvColumns

internal fun writeWorkoutCsv(output: Appendable, rows: List<WorkoutExportRow>) {
    output.append(setlyWorkoutCsvColumns.joinToString(",")).append("\r\n")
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
            csvText(row.workoutComment.orEmpty()),
            row.exerciseType.orEmpty(),
            row.routinePlanned.toString(),
            csvText(row.setId.orEmpty())
        ).joinToString(","))
        output.append("\r\n")
    }
}

internal fun writeMeasurementCsv(output: Appendable, rows: List<MeasurementExportRow>) {
    output.append(setlyMeasurementCsvColumns.joinToString(",")).append("\r\n")
    for (row in rows) {
        output.append(listOf(row.date, csvText(row.time), csvText(row.name), row.value.toString(),
            csvText(row.unit), csvText(row.comment)).joinToString(",")).append("\r\n")
    }
}

private fun csvText(value: String): String {
    // Spreadsheet software may interpret a text cell as a formula after opening a CSV.
    val prefix = if (value.trimStart().firstOrNull() in setOf('=', '+', '-', '@', '\'')) "'" else ""
    return "\"${prefix}${value.replace("\"", "\"\"")}\""
}
