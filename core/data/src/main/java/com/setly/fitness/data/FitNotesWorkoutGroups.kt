package com.setly.fitness.data

import android.database.sqlite.SQLiteDatabase
import com.setly.fitness.domain.FitNotesExerciseReference
import com.setly.fitness.domain.FitNotesWorkoutGroup
import com.setly.fitness.domain.WorkoutGroup
import java.time.LocalDate
import java.util.UUID

internal fun readFitNotesWorkoutGroups(db: SQLiteDatabase, limit: Int): List<FitNotesWorkoutGroup> {
    val members = db.readHistory(
        """
        SELECT member.workout_group_id, exercise.name, category.name, exercise.exercise_type_id
        FROM WorkoutGroupExercise member
        JOIN WorkoutGroup wg ON wg._id = member.workout_group_id AND wg.date = member.date
        LEFT JOIN exercise ON exercise._id = member.exercise_id
        LEFT JOIN Category category ON category._id = exercise.category_id
        WHERE wg.date <> ''
        ORDER BY member._id
        """.trimIndent(), "workout group exercise", limit
    ) { row ->
        val type = fitNotesExerciseTypes.getOrNull(row.integer(3)) ?: throw IllegalArgumentException()
        val name = row.getString(1)?.trim().orEmpty()
        val category = row.getString(2)?.trim().orEmpty()
        require(name.isNotBlank() && category.isNotBlank())
        row.getLong(0) to FitNotesExerciseReference(name, category, type)
    }.groupBy({ it.first }, { it.second })

    return db.readHistory(
        "SELECT _id, date, name, auto_jump_enabled, rest_timer_auto_start_enabled, colour FROM WorkoutGroup WHERE date <> '' ORDER BY _id",
        "workout group", limit - members.values.sumOf { it.size }
    ) { row ->
        val sourceId = row.getLong(0)
        val day = LocalDate.parse(row.getString(1))
        val name = row.getString(2).trim()
        require(name.isNotBlank())
        val id = UUID.nameUUIDFromBytes("fitnotes-workout-group:$sourceId:$day:$name".toByteArray(Charsets.UTF_8)).toString()
        val group = WorkoutGroup(id, day, name, emptyList(), row.integer(3) == 1, row.integer(4) == 1, row.integer(5))
        FitNotesWorkoutGroup(group, members[sourceId].orEmpty())
    }.filter { it.exercises.isNotEmpty() }
}
