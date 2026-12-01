package com.setly.fitness.data

import android.database.sqlite.SQLiteDatabase
import com.setly.fitness.domain.FitNotesExerciseReference
import com.setly.fitness.domain.FitNotesRepMaxFavourite
import com.setly.fitness.domain.MAX_GRID_REPS
import com.setly.fitness.domain.RepMaxFavourite
import java.util.UUID

internal fun readFitNotesRepMaxFavourites(db: SQLiteDatabase, limit: Int): List<FitNotesRepMaxFavourite> {
    val rows = db.readHistory(
        "SELECT _id, exercise_ids, rep_counts, is_default FROM RepMaxGridFavourite ORDER BY sort_order, _id",
        "rep-max favourite", limit
    ) { row ->
        val exercises = commaValues(row.getString(1)).map { it.toLong() }.distinct()
        val counts = commaValues(row.getString(2)).map { it.toInt() }.distinct().sorted()
        require(counts.all { it in 1..MAX_GRID_REPS })
        SourceFavourite(row.getLong(0), exercises, counts, row.integer(3) == 1)
    }
    if (rows.isEmpty()) return emptyList()
    val catalogue = db.readHistory(
        """
        SELECT e._id, e.name, c.name, e.exercise_type_id
        FROM exercise e LEFT JOIN Category c ON c._id = e.category_id
        """.trimIndent(), "favourite exercise"
    ) { row ->
        row.getLong(0) to FitNotesExerciseReference(
            row.getString(1).orEmpty().trim(), row.getString(2).orEmpty().trim(),
            fitNotesExerciseTypes.getOrNull(row.integer(3)) ?: throw IllegalArgumentException()
        )
    }.toMap()
    return rows.mapIndexedNotNull { index, row ->
        val exercises = row.exerciseIds.mapNotNull(catalogue::get).filter { it.name.isNotBlank() && it.category.isNotBlank() }
        if (row.exerciseIds.isNotEmpty() && exercises.isEmpty()) return@mapIndexedNotNull null
        val identity = "fitnotes-rep-max:${row.id}:${row.exerciseIds}:${row.counts}:$exercises"
        val id = UUID.nameUUIDFromBytes(identity.toByteArray(Charsets.UTF_8)).toString()
        val favourite = RepMaxFavourite(id, "FitNotes favourite ${index + 1}", emptyList(), row.counts, row.isDefault)
        FitNotesRepMaxFavourite(favourite, exercises)
    }
}

private data class SourceFavourite(val id: Long, val exerciseIds: List<Long>, val counts: List<Int>, val isDefault: Boolean)

private fun commaValues(text: String) = text.split(',').map(String::trim).filter(String::isNotEmpty)
