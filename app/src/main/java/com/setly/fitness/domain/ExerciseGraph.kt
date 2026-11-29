package com.setly.fitness.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class GraphMetric(val title: String, val unit: String, vararg val required: LogField) {
    MAX_WEIGHT("Max Weight", "kgs", LogField.WEIGHT),
    ESTIMATED_ONE_REP_MAX("Estimated 1RM", "kgs", LogField.WEIGHT, LogField.REPS),
    MAX_REPS("Max Reps", "reps", LogField.REPS),
    MAX_DISTANCE("Max Distance", "km", LogField.DISTANCE),
    MAX_TIME("Max Time", "seconds", LogField.TIME),
    MAX_VOLUME("Max Volume", "kg·reps", LogField.WEIGHT, LogField.REPS),
    MAX_SPEED("Max Speed", "km/h", LogField.DISTANCE, LogField.TIME),
    MAX_PACE("Max Pace", "min/km", LogField.DISTANCE, LogField.TIME),
    WORKOUT_VOLUME("Workout Volume", "kg·reps", LogField.WEIGHT, LogField.REPS),
    WORKOUT_REPS("Workout Reps", "reps", LogField.REPS),
    WORKOUT_DISTANCE("Workout Distance", "km", LogField.DISTANCE),
    WORKOUT_TIME("Workout Time", "seconds", LogField.TIME),
    WORKOUT_WEIGHT("Workout Weight", "kgs", LogField.WEIGHT),
    SETS("Sets", "sets"),
    WORKOUTS("Workouts", "workouts"),
    WEIGHT_FOR_REPS("Max Weight for Reps", "kgs", LogField.WEIGHT, LogField.REPS),
    PERSONAL_RECORDS("Personal Records", "kgs", LogField.WEIGHT, LogField.REPS);

    fun supports(type: ExerciseType) = required.all { it in type.fields }
}

enum class GraphGrouping(val title: String) {
    WORKOUT("Per Workout"), WEEK("Weekly"), MONTH("Monthly"), YEAR("Yearly");
    fun bucket(date: LocalDate): LocalDate = when (this) {
        WORKOUT -> date
        WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        MONTH -> date.withDayOfMonth(1)
        YEAR -> date.withDayOfYear(1)
    }
}

data class GraphPoint(val date: LocalDate, val value: Double)
data class GraphSeries(val label: String, val points: List<GraphPoint>)
data class ExerciseGraph(val series: List<GraphSeries>) {
    val points get() = series.flatMap { it.points }
}

/** Derives graphs without changing logs. PR baselines include history before the visible range. */
fun exerciseGraph(
    exercise: Exercise,
    history: List<WorkoutSet>,
    metric: GraphMetric,
    start: LocalDate? = null,
    end: LocalDate? = null,
    grouping: GraphGrouping = GraphGrouping.WORKOUT,
    repCounts: Set<Int> = emptySet()
): ExerciseGraph {
    require(start == null || end == null || !start.isAfter(end))
    if (!metric.supports(exercise.type)) return ExerciseGraph(emptyList())
    val valid = history.filter { it.exerciseId == exercise.id && it.completed && validateSet(exercise, it) }
        .sortedWith(compareBy<WorkoutSet> { it.date }.thenBy { it.createdAt }.thenBy { it.id })
    fun visible(date: LocalDate) = (start == null || !date.isBefore(start)) && (end == null || !date.isAfter(end))
    if (metric == GraphMetric.WEIGHT_FOR_REPS || metric == GraphMetric.PERSONAL_RECORDS) {
        val best = mutableMapOf<Int, Double>()
        val curves = sortedMapOf<Int, MutableList<GraphPoint>>()
        valid.filter { (it.reps ?: 0) > 0 }.groupBy { it.date }.forEach { (date, sets) ->
            sets.groupBy { it.reps!! }.forEach { (reps, entries) ->
                val weight = entries.maxOf { it.weightKg!! }
                val record = best[reps]?.let { weight > it } ?: true
                best[reps] = maxOf(best[reps] ?: weight, weight)
                if (visible(date) && (repCounts.isEmpty() || reps in repCounts) &&
                    (metric != GraphMetric.PERSONAL_RECORDS || record)) {
                    curves.getOrPut(reps) { mutableListOf() }.add(GraphPoint(date, weight))
                }
            }
        }
        return ExerciseGraph(curves.map { (reps, points) -> GraphSeries("$reps reps", points) })
    }
    val points = valid.filter { visible(it.date) }.groupBy { grouping.bucket(it.date) }.toSortedMap()
        .mapNotNull { (date, sets) ->
            val values = sets.mapNotNull { set ->
                when (metric) {
                    GraphMetric.MAX_WEIGHT, GraphMetric.WORKOUT_WEIGHT -> set.weightKg
                    GraphMetric.ESTIMATED_ONE_REP_MAX -> estimatedOneRepMax(set.weightKg ?: 0.0, set.reps ?: 0)
                    GraphMetric.MAX_REPS, GraphMetric.WORKOUT_REPS -> set.reps?.toDouble()
                    GraphMetric.MAX_DISTANCE, GraphMetric.WORKOUT_DISTANCE -> set.distanceKm
                    GraphMetric.MAX_TIME, GraphMetric.WORKOUT_TIME -> set.durationSeconds?.toDouble()
                    GraphMetric.MAX_VOLUME, GraphMetric.WORKOUT_VOLUME -> set.weightKg?.let { w -> set.reps?.let { w * it } }
                    GraphMetric.MAX_SPEED, GraphMetric.MAX_PACE -> {
                        val distance = set.distanceKm ?: 0.0
                        val seconds = set.durationSeconds ?: 0
                        if (distance <= 0.0 || seconds <= 0) null
                        else if (metric == GraphMetric.MAX_SPEED) distance * 3600.0 / seconds
                        else seconds / 60.0 / distance
                    }
                    GraphMetric.SETS -> 1.0
                    GraphMetric.WORKOUTS -> 1.0
                    else -> null
                }?.takeIf { it.isFinite() }
            }
            val value = when (metric) {
                GraphMetric.WORKOUT_VOLUME, GraphMetric.WORKOUT_REPS, GraphMetric.WORKOUT_DISTANCE,
                GraphMetric.WORKOUT_TIME, GraphMetric.WORKOUT_WEIGHT, GraphMetric.SETS -> values.sum()
                GraphMetric.WORKOUTS -> sets.map { it.date }.distinct().size.toDouble()
                GraphMetric.MAX_PACE -> values.minOrNull()
                else -> values.maxOrNull()
            }
            value?.takeIf { it.isFinite() }?.let { GraphPoint(date, it) }
        }
    return ExerciseGraph(if (points.isEmpty()) emptyList() else listOf(GraphSeries(metric.title, points)))
}

internal fun estimatedOneRepMax(weight: Double, reps: Int): Double? {
    if (weight <= 0.0 || reps <= 0) return null
    return weight / repMaxFactor(reps)
}

internal fun estimatedRepMaxes(displayedOneRepMax: Double): List<Pair<Int, Double>> {
    if (!displayedOneRepMax.isFinite() || displayedOneRepMax <= 0) return emptyList()
    return (1..15).map { reps ->
        val weight = displayedOneRepMax * repMaxFactor(reps)
        reps to (kotlin.math.floor(weight * 2) / 2)
    }
}

private fun repMaxFactor(reps: Int): Double =
    if (reps <= 10) 1.0278 - 0.0278 * reps else 1 / (1.0 + reps / 30.0)

/** Least-squares trend against calendar days, rather than evenly spaced array positions. */
fun trendLine(points: List<GraphPoint>): List<GraphPoint> {
    if (points.size < 2) return emptyList()
    val first = points.minOf { it.date }
    val last = points.maxOf { it.date }
    val xs = points.map { (it.date.toEpochDay() - first.toEpochDay()).toDouble() }
    val meanX = xs.average()
    val meanY = points.map { it.value }.average()
    val variance = xs.sumOf { (it - meanX) * (it - meanX) }
    if (variance == 0.0) return emptyList()
    val slope = points.indices.sumOf { (xs[it] - meanX) * (points[it].value - meanY) } / variance
    val intercept = meanY - slope * meanX
    return listOf(GraphPoint(first, intercept), GraphPoint(last, intercept + slope * (last.toEpochDay() - first.toEpochDay())))
}
