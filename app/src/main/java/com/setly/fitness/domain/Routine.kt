package com.setly.fitness.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class Routine(val id: String, val name: String, val days: List<RoutineDay>, val notes: String = "")

data class RoutineDay(
    val id: String, val name: String, val exercises: List<RoutineExercise>, val groups: List<RoutineGroup> = emptyList()
)

data class RoutineGroup(
    val id: String,
    val name: String,
    val exerciseIds: List<String>,
    val autoAdvance: Boolean = true,
    val startRestTimer: Boolean = false,
    val colourArgb: Int? = null
) {
    fun forWorkout(date: LocalDate) = WorkoutGroup(id, date, name, exerciseIds, autoAdvance, startRestTimer, colourArgb)
}

data class RoutineExercise(
    val id: String,
    val exerciseId: String,
    val setCount: Int,
    val target: RoutineTarget,
    val setTargets: List<RoutineTarget> = emptyList(),
    val startMode: RoutineStartMode? = null
)

data class RoutineTarget(
    val weightKg: Double? = null,
    val reps: Int? = null,
    val distanceKm: Double? = null,
    val seconds: Int? = null
)

enum class RoutineStartMode(val title: String) {
    MANUAL("Log as you go"),
    PREVIOUS("Use previous workout values"),
    TARGETS("Use planned targets"),
    TEMPLATE("Use routine instructions")
}

interface RoutineRepository {
    fun routines(): Flow<List<Routine>>
    suspend fun saveRoutineGroup(dayId: String, group: RoutineGroup)
    suspend fun deleteRoutineGroup(id: String)
    suspend fun saveRoutine(id: String, name: String)
    suspend fun updateRoutineNotes(id: String, notes: String)
    suspend fun duplicateRoutine(id: String, name: String): String
    suspend fun deleteRoutine(id: String)
    suspend fun saveRoutineDay(routineId: String, id: String, name: String)
    suspend fun deleteRoutineDay(id: String)
    suspend fun moveRoutineDay(routineId: String, id: String, direction: Int)
    suspend fun saveRoutineExercise(dayId: String, entry: RoutineExercise)
    suspend fun deleteRoutineExercise(id: String)
    suspend fun moveRoutineExercise(dayId: String, id: String, direction: Int)
    suspend fun moveExerciseToRoutineDay(id: String, destinationDayId: String)
    suspend fun addRoutineExercisesFromWorkout(dayId: String, date: LocalDate): Int
    suspend fun startRoutineDay(dayId: String, date: LocalDate, mode: RoutineStartMode): String
}
