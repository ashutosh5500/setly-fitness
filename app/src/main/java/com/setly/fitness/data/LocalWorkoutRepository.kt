package com.setly.fitness.data

import com.setly.fitness.domain.*
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class LocalWorkoutRepository(private val dao: WorkoutDao) : WorkoutRepository {
    override fun routines() = dao.routines().map { rows ->
        rows.map { row ->
            Routine(row.routine.id, row.routine.name, row.days.sortedBy { it.day.position }.map { day ->
                RoutineDay(day.day.id, day.day.name, day.exercises.sortedBy { it.position }.map { entry ->
                    RoutineExercise(entry.id, entry.exerciseId, entry.setCount,
                        RoutineTarget(entry.weightKg, entry.reps, entry.distanceKm, entry.seconds))
                })
            })
        }
    }

    override suspend fun saveRoutine(id: String, name: String) {
        require(name.isNotBlank()) { "Enter a routine name." }
        dao.saveRoutine(RoutineEntity(id, name.trim()))
    }

    override suspend fun deleteRoutine(id: String) = dao.deleteRoutine(id)

    override suspend fun saveRoutineDay(routineId: String, id: String, name: String) {
        require(name.isNotBlank()) { "Enter a day name." }
        dao.saveRoutineDay(routineId, id, name.trim())
    }

    override suspend fun deleteRoutineDay(id: String) = dao.deleteRoutineDay(id)

    override suspend fun moveRoutineDay(routineId: String, id: String, direction: Int) =
        dao.moveRoutineDay(routineId, id, direction)

    override suspend fun saveRoutineExercise(dayId: String, entry: RoutineExercise) {
        require(entry.setCount in 1..100) { "Enter a set count from 1 to 100." }
        val target = entry.target
        require(listOfNotNull(target.weightKg, target.distanceKm).all { it.isFinite() && it >= 0 } &&
            listOfNotNull(target.reps, target.seconds).all { it >= 0 }) { "Enter nonnegative targets or leave them blank." }
        dao.saveRoutineExercise(dayId, entry)
    }

    override suspend fun deleteRoutineExercise(id: String) = dao.deleteRoutineExercise(id)

    override suspend fun moveRoutineExercise(dayId: String, id: String, direction: Int) =
        dao.moveRoutineExercise(dayId, id, direction)

    override suspend fun startRoutineDay(dayId: String, date: LocalDate, mode: RoutineStartMode): String =
        dao.startRoutineDay(dayId, date.toString(), mode)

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
            set.distanceKm, set.durationSeconds, set.note, set.completed, set.createdAt, routinePlanned = set.routinePlanned))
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
    distanceKm, durationSeconds, note, completed, createdAt, routinePlanned)
