package com.setly.fitness.domain

internal data class ExercisePersonalRecord(
    val set: WorkoutSet, val exactRepBest: Boolean, val estimatedBestKg: Double?
)

internal fun exercisePersonalRecords(exercise: Exercise, history: List<WorkoutSet>): List<ExercisePersonalRecord> {
    if (exercise.type != ExerciseType.WEIGHT_REPS) return emptyList()
    val chronological = history.asSequence()
        .filter { it.exerciseId == exercise.id && it.completed }
        .sortedWith(compareBy<WorkoutSet> { it.date }.thenBy { it.createdAt }.thenBy { it.id })
    val byReps = mutableMapOf<Int, Double>()
    var bestEstimate = 0.0
    return buildList {
        for (set in chronological) {
            val weight = set.weightKg ?: continue
            val reps = set.reps ?: continue
            val estimate = estimatedOneRepMax(weight, reps)?.takeIf { it.isFinite() } ?: continue
            val exact = weight > (byReps[reps] ?: 0.0)
            val estimated = estimate.takeIf { it > bestEstimate }
            if (exact) byReps[reps] = weight
            if (estimated != null) bestEstimate = estimated
            if (exact || estimated != null) add(ExercisePersonalRecord(set, exact, estimated))
        }
    }
}
