package com.setly.fitness.domain

internal data class ExercisePersonalRecord(
    val set: WorkoutSet, val actualBest: Boolean, val estimatedBestKg: Double?
)

private val recordOrder = compareBy<WorkoutSet> { it.date }.thenBy { it.createdAt }.thenBy { it.id }

private fun eligibleRecordSets(exercise: Exercise, history: List<WorkoutSet>): List<WorkoutSet> {
    if (exercise.type != ExerciseType.WEIGHT_REPS) return emptyList()
    return history.filter {
        it.exerciseId == exercise.id && it.completed &&
            it.weightKg?.let { weight -> weight.isFinite() && weight > 0 } == true &&
            (it.reps ?: 0) > 0
    }.sortedWith(recordOrder)
}

internal fun exercisePersonalRecords(
    exercise: Exercise, history: List<WorkoutSet>, estimatedRepLimit: Int? = null
): List<ExercisePersonalRecord> {
    // A heavier set with at least as many reps also establishes the lower-rep maximum.
    val frontier = java.util.TreeMap<Int, Double>()
    var bestEstimate = 0.0
    return buildList {
        for (set in eligibleRecordSets(exercise, history)) {
            val weight = requireNotNull(set.weightKg)
            val reps = requireNotNull(set.reps)
            val actual = weight > (frontier.ceilingEntry(reps)?.value ?: 0.0)
            if (actual) {
                while (true) {
                    val lower = frontier.lowerEntry(reps) ?: break
                    if (lower.value > weight) break
                    frontier.remove(lower.key)
                }
                frontier[reps] = weight
            }
            val estimate = if (estimatedRepLimit == null || reps <= estimatedRepLimit) {
                estimatedOneRepMax(weight, reps)?.takeIf { it.isFinite() && it > bestEstimate }
            } else null
            if (estimate != null) bestEstimate = estimate
            if (actual || estimate != null) add(ExercisePersonalRecord(set, actual, estimate))
        }
    }
}

internal fun actualRepMaxes(exercise: Exercise, history: List<WorkoutSet>): List<Pair<Int, WorkoutSet>> {
    val best = arrayOfNulls<WorkoutSet>(15)
    for (set in eligibleRecordSets(exercise, history)) {
        val weight = requireNotNull(set.weightKg)
        for (index in 0 until requireNotNull(set.reps).coerceAtMost(best.size)) {
            if (weight > (best[index]?.weightKg ?: 0.0)) best[index] = set
        }
    }
    return best.mapIndexedNotNull { index, set -> set?.let { index + 1 to it } }
}
