package com.setly.fitness.domain

import com.setly.fitness.domain.settings.AppSettings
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

data class Exercise(val id: String, val name: String, val category: String, val type: ExerciseType, val archived: Boolean = false)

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
    val createdAt: Long = System.currentTimeMillis(),
    val routinePlanned: Boolean = false
) {
    fun value(field: LogField): Double? = when (field) {
        LogField.WEIGHT -> weightKg
        LogField.REPS -> reps?.toDouble()
        LogField.DISTANCE -> distanceKm
        LogField.TIME -> durationSeconds?.toDouble()
    }
}

fun validateSet(exercise: Exercise, set: WorkoutSet): Boolean {
    if (set.exerciseId != exercise.id) return false
    val values = exercise.type.fields.map(set::value)
    return values.all { it != null && it.isFinite() && it >= 0 } &&
        values.any { it != null && it > 0 }
}

data class WorkoutCopyDetails(
    val groups: Boolean = true,
    val setNotes: Boolean = true,
    val workoutComment: Boolean = false
)

interface WorkoutRepository : RoutineRepository, BodyMeasurementRepository {
    fun repMaxRecords(): Flow<List<RepMaxRecord>>
    fun repMaxFavourites(): Flow<List<RepMaxFavourite>>
    suspend fun saveRepMaxFavourite(favourite: RepMaxFavourite)
    suspend fun setDefaultRepMaxFavourite(id: String?)
    suspend fun deleteRepMaxFavourite(id: String)
    fun exercises(): Flow<List<Exercise>>
    fun trainingTotals(start: LocalDate?, end: LocalDate, category: String?, exerciseId: String?): Flow<List<DailyTrainingTotals>>
    fun trainingBreakdown(start: LocalDate?, end: LocalDate, category: String?, exerciseId: String?,
        byExercise: Boolean): Flow<List<TrainingBreakdown>>
    fun workoutCategories(category: String?, exerciseId: String?): Flow<Map<LocalDate, List<String>>>
    fun workoutGroups(date: LocalDate): Flow<List<WorkoutGroup>>
    suspend fun saveWorkoutGroup(group: WorkoutGroup)
    suspend fun deleteWorkoutGroup(id: String)
    fun workoutTiming(date: LocalDate): Flow<WorkoutTiming?>
    fun runningWorkoutTiming(): Flow<WorkoutTiming?>
    suspend fun startWorkoutTimer(date: LocalDate)
    suspend fun stopWorkoutTimer(date: LocalDate)
    suspend fun saveWorkoutTiming(timing: WorkoutTiming)
    suspend fun deleteWorkoutTiming(date: LocalDate)
    fun workoutComment(date: LocalDate): Flow<String>
    suspend fun saveWorkoutComment(date: LocalDate, comment: String)
    fun sets(date: LocalDate): Flow<List<WorkoutSet>>
    suspend fun importFitNotesSets(rows: List<FitNotesSet>): FitNotesImportResult
    suspend fun importFitNotesBackup(data: FitNotesBackupData): FitNotesImportResult
    suspend fun workoutExportRows(): List<WorkoutExportRow>
    fun history(exerciseId: String): Flow<List<WorkoutSet>>
    fun exerciseGoals(): Flow<List<ExerciseGoal>>
    fun exerciseGoalHistory(): Flow<List<WorkoutSet>>
    suspend fun saveExerciseGoal(goal: ExerciseGoal)
    suspend fun swapExerciseGoals(id: String, otherId: String)
    suspend fun deleteExerciseGoal(id: String)
    suspend fun moveWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>, includeTime: Boolean = false, includeComment: Boolean = false): Int
    suspend fun copyWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>? = null,
        settings: AppSettings = AppSettings(), includeTime: Boolean = false,
        details: WorkoutCopyDetails = WorkoutCopyDetails()): Int
    suspend fun initialize()
    suspend fun renameExerciseCategory(from: String, to: String)
    suspend fun setExerciseArchived(id: String, archived: Boolean)
    suspend fun updateExerciseDetails(id: String, name: String, category: String)
    suspend fun saveExercise(exercise: Exercise)
    suspend fun saveSet(set: WorkoutSet, settings: AppSettings = AppSettings())
    suspend fun replaceWorkoutExercise(date: LocalDate, exerciseId: String, replacementId: String)
    suspend fun removeWorkoutExercise(date: LocalDate, exerciseId: String)
    suspend fun deleteSet(id: String)
    suspend fun deleteWorkoutHistory()
}
