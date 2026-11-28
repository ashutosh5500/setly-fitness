package com.setly.fitness.domain

import java.time.LocalDate

data class DailyTrainingTotals(
    val date: LocalDate, val sets: Long, val reps: Long, val volumeKg: Double,
    val durationSeconds: Double? = null
)

data class TrainingBreakdown(
    val label: String, val workouts: Long, val sets: Long, val reps: Long, val volumeKg: Double
) {
    fun value(metric: GraphMetric): Double = when (metric) {
        GraphMetric.WORKOUTS -> workouts.toDouble()
        GraphMetric.SETS -> sets.toDouble()
        GraphMetric.WORKOUT_REPS -> reps.toDouble()
        GraphMetric.WORKOUT_VOLUME -> volumeKg
        else -> error("Unsupported breakdown metric: $metric")
    }
}

internal fun trainingGraph(
    totals: List<DailyTrainingTotals>,
    metric: GraphMetric,
    grouping: GraphGrouping
): ExerciseGraph {
    val points = totals.groupBy { grouping.bucket(it.date) }.toSortedMap().mapNotNull { (period, days) ->
        val value = when (metric) {
            GraphMetric.WORKOUTS -> days.size.toDouble()
            GraphMetric.SETS -> days.sumOf { it.sets }.toDouble()
            GraphMetric.WORKOUT_REPS -> days.sumOf { it.reps }.toDouble()
            GraphMetric.WORKOUT_VOLUME -> days.sumOf { it.volumeKg }
            GraphMetric.WORKOUT_TIME -> days.mapNotNull { it.durationSeconds }
                .takeIf { it.isNotEmpty() }?.sum() ?: return@mapNotNull null
            else -> error("Unsupported analysis metric: $metric")
        }
        value.takeIf { it.isFinite() }?.let { GraphPoint(period, it) }
    }
    return ExerciseGraph(if (points.isEmpty()) emptyList() else listOf(GraphSeries(metric.title, points)))
}
