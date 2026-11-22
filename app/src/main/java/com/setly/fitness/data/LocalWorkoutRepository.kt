package com.setly.fitness.data

import com.setly.fitness.domain.*
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class LocalWorkoutRepository(private val dao: WorkoutDao) : WorkoutRepository {
    override fun exercises() = dao.exercises().map { rows ->
        rows.map { Exercise(it.id, it.name, it.category, ExerciseType.valueOf(it.type), it.archived) }
    }
    override fun workoutDates(category: String?, exerciseId: String?) =
        dao.workoutDates(category, exerciseId).map { dates -> dates.map(LocalDate::parse) }
    override fun workoutComment(date: LocalDate) = dao.workoutComment(date.toString()).map { it.orEmpty() }

    override suspend fun saveWorkoutComment(date: LocalDate, comment: String) {
        val day = date.toString()
        if (comment.isBlank()) dao.deleteWorkoutComment(day)
        else dao.saveWorkoutComment(WorkoutCommentEntity(day, comment.trim()))
    }

    override fun sets(date: LocalDate) = dao.sets(date.toString()).map { it.map(SetEntity::toDomain) }
    override fun history(exerciseId: String) = dao.history(exerciseId).map { it.map(SetEntity::toDomain) }

    override suspend fun moveWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>): Int {
        require(source != destination) { "Choose a different day to move to." }
        return dao.moveWorkout(source.toString(), destination.toString(), selectedIds)
    }

    override suspend fun copyWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>?): Int {
        require(source != destination) { "Choose a different day to copy from." }
        return dao.copyWorkout(source.toString(), destination.toString(), selectedIds)
    }

    override suspend fun initialize() {
        dao.seed(defaultExerciseCatalogue)
    }

    override suspend fun renameExerciseCategory(from: String, to: String) {
        val destination = to.trim()
        require(destination.isNotEmpty() && destination != from) { "Enter a different category name." }
        val updated = dao.renameExerciseCategory(from, destination, System.currentTimeMillis())
        require(updated > 0) { "This category is no longer available." }
    }

    override suspend fun setExerciseArchived(id: String, archived: Boolean) =
        dao.setExerciseArchived(id, archived, System.currentTimeMillis())

    override suspend fun updateExerciseDetails(id: String, name: String, category: String) {
        require(name.isNotBlank() && category.isNotBlank()) { "Enter a name and category." }
        val updated = dao.updateExerciseDetails(id, name.trim(), category.trim(), System.currentTimeMillis())
        require(updated == 1) { "This exercise is no longer available." }
    }

    override suspend fun saveExercise(exercise: Exercise) {
        require(exercise.name.isNotBlank() && exercise.category.isNotBlank())
        dao.insertExercise(ExerciseEntity(exercise.id, exercise.name.trim(), exercise.category.trim(), exercise.type.name))
    }

    override suspend fun saveSet(set: WorkoutSet) {
        dao.saveSet(SetEntity(set.id, set.exerciseId, set.date.toString(), set.weightKg, set.reps,
            set.distanceKm, set.durationSeconds, set.note, set.completed, set.createdAt))
    }

    override suspend fun replaceWorkoutExercise(date: LocalDate, exerciseId: String, replacementId: String) {
        val updated = dao.replaceWorkoutExercise(date.toString(), exerciseId, replacementId, System.currentTimeMillis())
        require(updated > 0) { "No sets could be moved. Choose an exercise with the same tracking type." }
    }

    override suspend fun removeWorkoutExercise(date: LocalDate, exerciseId: String) =
        dao.removeWorkoutExercise(date.toString(), exerciseId, System.currentTimeMillis())

    override suspend fun deleteSet(id: String) = dao.deleteSet(id, System.currentTimeMillis())
}

private fun SetEntity.toDomain() = WorkoutSet(id, exerciseId, LocalDate.parse(date), weightKg, reps,
    distanceKm, durationSeconds, note, completed, createdAt)
