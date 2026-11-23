package com.setly.fitness.domain

import java.time.LocalDate

data class FitNotesSet(val exerciseName: String, val category: String, val type: ExerciseType, val set: WorkoutSet)

data class FitNotesBackupData(
    val sets: List<FitNotesSet>,
    val measurements: List<FitNotesMeasurement>,
    val workoutComments: Map<LocalDate, String>,
    val measurementGoals: List<FitNotesMeasurementGoal>,
    val routines: List<FitNotesRoutine> = emptyList()
)

data class FitNotesRoutine(val id: String, val name: String, val notes: String, val days: List<FitNotesRoutineDay>)

data class FitNotesRoutineDay(val name: String, val exercises: List<FitNotesRoutineExercise>)

data class FitNotesRoutineExercise(
    val name: String,
    val category: String,
    val type: ExerciseType,
    val mode: RoutineStartMode,
    val targets: List<RoutineTarget>
)

data class FitNotesMeasurementGoal(
    val name: String,
    val unit: String,
    val target: Double,
    val direction: GoalDirection
)

data class FitNotesImportResult(val imported: Int, val skipped: Int)
