package com.setly.fitness.data

import com.setly.fitness.domain.*
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class LocalWorkoutRepository(private val dao: WorkoutDao) : WorkoutRepository {
    override fun exercises() = dao.exercises().map { rows ->
        rows.map { Exercise(it.id, it.name, it.category, ExerciseType.valueOf(it.type)) }
    }
    override fun sets(date: LocalDate) = dao.sets(date.toString()).map { it.map(SetEntity::toDomain) }
    override fun history(exerciseId: String) = dao.history(exerciseId).map { it.map(SetEntity::toDomain) }

    override suspend fun copyPreviousWorkout(date: LocalDate) = dao.copyPreviousWorkout(date.toString())

    override suspend fun initialize() {
        // Small original starter library; full reference catalogue is tracked in the parity checklist.
        dao.seed(listOf(
            ExerciseEntity("bench-press", "Bench Press", "Chest", ExerciseType.WEIGHT_REPS.name, 0),
            ExerciseEntity("squat", "Squat", "Legs", ExerciseType.WEIGHT_REPS.name, 0),
            ExerciseEntity("deadlift", "Deadlift", "Back", ExerciseType.WEIGHT_REPS.name, 0),
            ExerciseEntity("pull-up", "Pull Up", "Back", ExerciseType.REPS.name, 0),
            ExerciseEntity("running", "Running", "Cardio", ExerciseType.DISTANCE_TIME.name, 0),
            ExerciseEntity("plank", "Plank", "Core", ExerciseType.TIME.name, 0)
        ))
    }

    override suspend fun saveExercise(exercise: Exercise) {
        require(exercise.name.isNotBlank() && exercise.category.isNotBlank())
        dao.insertExercise(ExerciseEntity(exercise.id, exercise.name.trim(), exercise.category.trim(), exercise.type.name))
    }

    override suspend fun saveSet(set: WorkoutSet) {
        dao.saveSet(SetEntity(set.id, set.exerciseId, set.date.toString(), set.weightKg, set.reps,
            set.distanceKm, set.durationSeconds, set.note, set.completed, set.createdAt))
    }

    override suspend fun deleteSet(id: String) = dao.deleteSet(id, System.currentTimeMillis())
}

private fun SetEntity.toDomain() = WorkoutSet(id, exerciseId, LocalDate.parse(date), weightKg, reps,
    distanceKm, durationSeconds, note, completed, createdAt)
