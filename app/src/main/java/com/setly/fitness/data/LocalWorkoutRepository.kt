package com.setly.fitness.data

import com.setly.fitness.domain.*
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class LocalWorkoutRepository(private val dao: WorkoutDao) : WorkoutRepository {
    override fun measurementGoal(typeId: String) = dao.measurementGoal(typeId).map { row ->
        row?.let { MeasurementGoal(it.typeId, it.target, GoalDirection.valueOf(it.direction)) }
    }

    override suspend fun saveMeasurementGoal(goal: MeasurementGoal) {
        require(goal.target.isFinite() && goal.target > 0) { "Enter a positive target." }
        dao.saveMeasurementGoal(MeasurementGoalEntity(goal.typeId, goal.target, goal.direction.name))
    }

    override suspend fun deleteMeasurementGoal(typeId: String) = dao.deleteMeasurementGoal(typeId)

    override fun measurementTypes() = dao.measurementTypes().map { rows ->
        rows.map { MeasurementType(it.id, it.name, it.unit) }
    }

    override fun measurements(typeId: String) = dao.measurements(typeId).map { rows ->
        rows.map { MeasurementEntry(it.typeId, LocalDate.parse(it.date), it.value, it.id, it.time, it.comment) }
    }

    override suspend fun addMeasurementType(type: MeasurementType) {
        require(type.name.isNotBlank() && type.unit.isNotBlank()) { "Enter a name and unit." }
        dao.addMeasurementType(MeasurementTypeEntity(type.id, type.name.trim(), type.unit.trim()))
    }

    override suspend fun saveMeasurement(entry: MeasurementEntry, editing: Boolean) {
        require(entry.value.isFinite() && entry.value > 0) { "Enter a positive measurement." }
        val row = MeasurementEntryEntity(entry.id, entry.typeId, entry.date.toString(), entry.value, entry.time, entry.comment)
        if (editing) {
            require(dao.updateMeasurement(row) == 1) { "This entry is no longer available." }
        } else {
            require(dao.insertMeasurement(row) != -1L) { "An entry already exists on this date. Edit it in History." }
        }
    }

    override suspend fun deleteMeasurement(id: String) = dao.deleteMeasurement(id)

    override suspend fun importFitNotesBackup(data: FitNotesBackupData) = dao.importFitNotesBackup(data)

    override suspend fun importFitNotesMeasurements(rows: List<FitNotesMeasurement>) = dao.importFitNotesMeasurements(rows)

    override fun routines() = dao.routines().map { rows ->
        rows.map { row ->
            Routine(row.routine.id, row.routine.name, row.days.sortedBy { it.day.position }.map { day ->
                RoutineDay(day.day.id, day.day.name, day.exercises.sortedBy { it.entry.position }.map { item ->
                    val entry = item.entry
                    RoutineExercise(
                        entry.id, entry.exerciseId, entry.setCount,
                        RoutineTarget(entry.weightKg, entry.reps, entry.distanceKm, entry.seconds),
                        item.targets.sortedBy { it.position }.map { RoutineTarget(it.weightKg, it.reps, it.distanceKm, it.seconds) },
                        entry.startMode?.let(RoutineStartMode::valueOf)
                    )
                })
            }, row.routine.notes)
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
        require(entry.setTargets.isEmpty() || entry.setTargets.size == entry.setCount) { "Enter a target for each set." }
        require(entry.target.hasValidValues() && entry.setTargets.all { it.hasValidValues() }) {
            "Enter nonnegative targets or leave them blank."
        }
        require(entry.startMode != RoutineStartMode.TEMPLATE)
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
    override fun trainingTotals(start: LocalDate?, end: LocalDate, category: String?, exerciseId: String?) =
        dao.trainingTotals(start?.toString(), end.toString(), category, exerciseId).map { rows ->
            rows.map { DailyTrainingTotals(LocalDate.parse(it.date), it.sets, it.reps, it.volumeKg) }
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
    override suspend fun importFitNotesSets(rows: List<FitNotesSet>) = dao.importFitNotesSets(rows)

    override suspend fun workoutExportRows() = dao.workoutExportRows()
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
        val weight = MeasurementType.BodyWeight
        dao.seedMeasurementType(MeasurementTypeEntity(weight.id, weight.name, weight.unit))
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
