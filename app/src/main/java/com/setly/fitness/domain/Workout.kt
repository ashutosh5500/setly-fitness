package com.setly.fitness.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

enum class LogField(val label: String) { WEIGHT("Weight (kg)"), REPS("Reps"), DISTANCE("Distance (km)"), TIME("Time (seconds)") }

enum class ExerciseType(val title: String, val fields: List<LogField>) {
    WEIGHT_REPS("Weight and reps", listOf(LogField.WEIGHT, LogField.REPS)),
    DISTANCE_TIME("Distance and time", listOf(LogField.DISTANCE, LogField.TIME)),
    REPS("Reps", listOf(LogField.REPS)),
    TIME("Time", listOf(LogField.TIME)),
    WEIGHT("Weight", listOf(LogField.WEIGHT)),
    DISTANCE("Distance", listOf(LogField.DISTANCE)),
    WEIGHT_DISTANCE("Weight and distance", listOf(LogField.WEIGHT, LogField.DISTANCE)),
    WEIGHT_TIME("Weight and time", listOf(LogField.WEIGHT, LogField.TIME)),
    REPS_DISTANCE("Reps and distance", listOf(LogField.REPS, LogField.DISTANCE)),
    REPS_TIME("Reps and time", listOf(LogField.REPS, LogField.TIME))
}

data class Exercise(val id: String, val name: String, val category: String, val type: ExerciseType)

data class WorkoutSet(
    val id: String,
    val exerciseId: String,
    val date: LocalDate,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val distanceKm: Double? = null,
    val durationSeconds: Int? = null,
    val note: String = "",
    val completed: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun value(field: LogField): Double? = when (field) {
        LogField.WEIGHT -> weightKg
        LogField.REPS -> reps?.toDouble()
        LogField.DISTANCE -> distanceKm
        LogField.TIME -> durationSeconds?.toDouble()
    }
}

fun validateSet(exercise: Exercise, set: WorkoutSet): Boolean =
    set.exerciseId == exercise.id && exercise.type.fields.all { field ->
        val value = set.value(field)
        value != null && value.isFinite() && value >= 0 &&
            (field == LogField.WEIGHT || value > 0)
    }

interface WorkoutRepository {
    fun exercises(): Flow<List<Exercise>>
    fun sets(date: LocalDate): Flow<List<WorkoutSet>>
    fun history(exerciseId: String): Flow<List<WorkoutSet>>
    suspend fun copyPreviousWorkout(date: LocalDate): Int
    suspend fun initialize()
    suspend fun saveExercise(exercise: Exercise)
    suspend fun saveSet(set: WorkoutSet)
    suspend fun deleteSet(id: String)
}
