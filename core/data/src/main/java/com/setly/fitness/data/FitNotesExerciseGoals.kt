package com.setly.fitness.data

import android.database.sqlite.SQLiteDatabase
import com.setly.fitness.domain.ExerciseGoal
import com.setly.fitness.domain.ExerciseGoalMetric
import com.setly.fitness.domain.FitNotesExerciseGoal
import java.time.LocalDate
import java.util.UUID

internal fun readFitNotesExerciseGoals(db: SQLiteDatabase, limit: Int): List<FitNotesExerciseGoal> =
    db.readHistory(
        """
        SELECT g._id, g.type_id, g.metric_weight, g.reps, g.unit, g.title,
            g.target_date, g.distance, g.duration_seconds, g.start_date,
            e.name, c.name, e.exercise_type_id
        FROM Goal g
        LEFT JOIN exercise e ON e._id = g.exercise_id
        LEFT JOIN Category c ON c._id = e.category_id
        ORDER BY g.sort_order, g._id
        """.trimIndent(), "exercise goal", limit
    ) { row ->
        val metricId = row.integer(1)
        val metric = ExerciseGoalMetric.entries.firstOrNull { it.fitNotesId == metricId }
            ?: throw IllegalArgumentException()
        val name = row.getString(10)?.trim().orEmpty()
        val category = row.getString(11)?.trim().orEmpty()
        val type = fitNotesExerciseTypes.getOrNull(row.integer(12)) ?: throw IllegalArgumentException()
        require(name.isNotBlank() && category.isNotBlank() && metric.supports(type))
        val target = when (metric.graphMetric.unit) {
            "reps" -> row.integer(3).toDouble()
            "seconds" -> row.integer(8).toDouble()
            "km" -> distanceKm(row.decimal(7), row.integer(4))
            else -> row.decimal(2)
        }
        val start = row.getString(9)?.takeIf { it.isNotBlank() }?.let(LocalDate::parse)
        val deadline = row.getString(6)?.takeIf { it.isNotBlank() }?.let(LocalDate::parse)
        val title = row.getString(5).orEmpty()
        val reps = if (metric == ExerciseGoalMetric.WEIGHT_AND_REPS) row.integer(3) else null
        val identity = listOf("fitnotes-goal", row.getLong(0), name, category, type, metricId, target, start, deadline, title, reps)
            .joinToString("") { val value = it.toString(); "${value.length}:$value" }
        val id = UUID.nameUUIDFromBytes(identity.toByteArray(Charsets.UTF_8)).toString()
        FitNotesExerciseGoal(name, category, type, ExerciseGoal("", metric, target, start, deadline, reps, title, id))
    }
