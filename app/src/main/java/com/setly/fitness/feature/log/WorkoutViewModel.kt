package com.setly.fitness.feature.log

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseGoal
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.MeasurementEntry
import com.setly.fitness.domain.MeasurementExportRow
import com.setly.fitness.domain.MeasurementGoal
import com.setly.fitness.domain.MeasurementType
import com.setly.fitness.domain.RepMaxFavourite
import com.setly.fitness.domain.RoutineExercise
import com.setly.fitness.domain.RoutineGroup
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.WorkoutCopyDetails
import com.setly.fitness.domain.WorkoutExportRow
import com.setly.fitness.domain.WorkoutGroup
import com.setly.fitness.domain.WorkoutRepository
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.WorkoutTiming
import com.setly.fitness.domain.exercisePersonalRecords
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.validateSet
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WorkoutViewModel @Inject internal constructor(
    private val repository: WorkoutRepository,
    private val saved: SavedStateHandle,
    @ApplicationContext appContext: Context?,
    private val operations: WorkoutOperations
) : ViewModel() {
    constructor(repository: WorkoutRepository, saved: SavedStateHandle) :
        this(repository, saved, null, WorkoutOperations())

    val date = saved.getStateFlow("date", LocalDate.now().toString())
    val selectedId = saved.getStateFlow("exercise", "")
    val exercises = repository.exercises().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val measurementTypes = repository.measurementTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun measurementGoal(typeId: String) = repository.measurementGoal(typeId)

    fun saveMeasurementGoal(goal: MeasurementGoal, done: () -> Unit) = perform {
        repository.saveMeasurementGoal(goal)
        done()
    }

    fun deleteMeasurementGoal(typeId: String, done: () -> Unit) = perform {
        repository.deleteMeasurementGoal(typeId)
        done()
    }

    fun measurements(typeId: String) = repository.measurements(typeId)

    fun addMeasurementType(type: MeasurementType, done: () -> Unit) = perform {
        repository.addMeasurementType(type)
        done()
    }

    fun renameMeasurementType(id: String, name: String, done: () -> Unit) = perform {
        repository.renameMeasurementType(id, name)
        done()
    }

    fun changeMeasurementUnit(type: MeasurementType, unit: String, factor: Double?, done: () -> Unit) =
        perform("Could not update the measurement unit.") {
            repository.changeMeasurementUnit(type.id, type.unit, unit, factor)
            done()
        }

    fun removeMeasurementType(id: String, done: () -> Unit) = perform {
        repository.removeMeasurementType(id)
        done()
    }

    fun saveMeasurement(entry: MeasurementEntry, editing: Boolean, done: () -> Unit) = perform {
        repository.saveMeasurement(entry, editing)
        done()
    }

    fun deleteMeasurement(id: String, done: () -> Unit) = perform {
        repository.deleteMeasurement(id)
        done()
    }

    val routines = repository.routines().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    internal val restTimer = RestTimerState(saved, appContext)

    fun saveRoutine(id: String, name: String, done: () -> Unit) = perform {
        repository.saveRoutine(id, name)
        done()
    }

    internal fun updateRoutineNotes(id: String, notes: String, done: () -> Unit) = perform {
        repository.updateRoutineNotes(id, notes)
        done()
    }

    internal fun duplicateRoutine(id: String, name: String, done: (String) -> Unit) = perform {
        done(repository.duplicateRoutine(id, name))
    }

    fun deleteRoutine(id: String, done: () -> Unit) = perform {
        repository.deleteRoutine(id)
        done()
    }

    fun saveRoutineDay(routineId: String, id: String, name: String, done: () -> Unit) = perform {
        repository.saveRoutineDay(routineId, id, name)
        done()
    }

    fun deleteRoutineDay(id: String, done: () -> Unit) = perform {
        repository.deleteRoutineDay(id)
        done()
    }

    fun moveRoutineDay(routineId: String, id: String, direction: Int) = perform {
        repository.moveRoutineDay(routineId, id, direction)
    }

    fun saveRoutineExercise(dayId: String, entry: RoutineExercise, done: () -> Unit) = perform {
        repository.saveRoutineExercise(dayId, entry)
        done()
    }

    fun deleteRoutineExercise(id: String, done: () -> Unit) = perform {
        repository.deleteRoutineExercise(id)
        done()
    }

    fun moveRoutineExercise(dayId: String, id: String, direction: Int) = perform {
        repository.moveRoutineExercise(dayId, id, direction)
    }

    internal fun moveExerciseToRoutineDay(id: String, destinationDayId: String, done: () -> Unit) = perform {
        repository.moveExerciseToRoutineDay(id, destinationDayId)
        done()
    }

    internal fun addRoutineExercisesFromWorkout(dayId: String, date: LocalDate, done: (Int) -> Unit) = perform {
        done(repository.addRoutineExercisesFromWorkout(dayId, date))
    }

    fun startRoutineDay(dayId: String, day: LocalDate, mode: RoutineStartMode, done: (String) -> Unit) = perform {
        val firstExercise = repository.startRoutineDay(dayId, day, mode)
        done(firstExercise)
    }

    fun trainingTotals(start: LocalDate?, end: LocalDate, category: String?, exerciseId: String?) =
        repository.trainingTotals(start, end, category, exerciseId)

    internal fun trainingBreakdown(start: LocalDate?, end: LocalDate, category: String?, exerciseId: String?,
        byExercise: Boolean) = repository.trainingBreakdown(start, end, category, exerciseId, byExercise)

    fun streak(today: LocalDate, settings: AppSettings) =
        repository.trainingTotals(null, today, null, null)
            .map { rows -> com.setly.fitness.domain.workoutStreak(rows.map { it.date }, today, settings) }
            .flowOn(Dispatchers.Default)

    fun workoutCategories(category: String?, exerciseId: String?) = repository.workoutCategories(category, exerciseId)
    val history = selectedId.flatMapLatest { repository.history(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val busy = operations.busy
    val error = operations.error
    init { perform { repository.initialize() } }
    fun moveDate(days: Long, skipEmpty: Boolean = false) {
        val origin = LocalDate.parse(date.value)
        if (!skipEmpty) {
            setDate(origin.plusDays(days))
            return
        }
        perform("Could not find the next workout day.") {
            val dates = repository.workoutCategories(null, null).first().keys + LocalDate.now()
            val destination = if (days < 0) dates.filter { it < origin }.maxOrNull()
                else dates.filter { it > origin }.minOrNull()
            if (destination != null && date.value == origin.toString()) setDate(destination)
        }
    }
    fun today() { setDate(LocalDate.now()) }
    fun setDate(date: LocalDate) { saved["date"] = date.toString() }
    internal fun saveRoutineGroup(dayId: String, group: RoutineGroup, done: () -> Unit) =
        perform("Could not save the routine group. An exercise can belong to one group per routine day.") {
            repository.saveRoutineGroup(dayId, group)
            done()
        }

    internal fun deleteRoutineGroup(id: String, done: () -> Unit) = perform("Could not remove the routine group.") {
        repository.deleteRoutineGroup(id)
        done()
    }

    internal fun workoutGroups(day: LocalDate) = repository.workoutGroups(day)

    internal fun saveWorkoutGroup(group: WorkoutGroup, done: () -> Unit) =
        perform("Could not save the group. An exercise can belong to one group per day.") {
            repository.saveWorkoutGroup(group)
            done()
        }

    /** Moves an exercise out of [from] (dissolving it if fewer than two remain) and/or into [to]. */
    internal fun moveExerciseToGroup(exerciseId: String, from: WorkoutGroup?, to: WorkoutGroup?) =
        perform("Could not change the group. An exercise can belong to one group per day.") {
            if (from != null) {
                val rest = from.exerciseIds - exerciseId
                if (rest.size >= 2) repository.saveWorkoutGroup(from.copy(exerciseIds = rest))
                else repository.deleteWorkoutGroup(from.id)
            }
            if (to != null) repository.saveWorkoutGroup(to.copy(exerciseIds = to.exerciseIds + exerciseId))
        }

    internal fun deleteWorkoutGroup(id: String, done: () -> Unit) = perform("Could not remove the group.") {
        repository.deleteWorkoutGroup(id)
        done()
    }

    internal fun workoutTiming(day: LocalDate) = repository.workoutTiming(day)
    internal fun runningWorkoutTiming() = repository.runningWorkoutTiming()

    internal fun startWorkoutTimer(day: LocalDate, done: () -> Unit) = perform("Could not start the workout timer.") {
        repository.startWorkoutTimer(day)
        done()
    }

    internal fun stopWorkoutTimer(day: LocalDate) = perform("Could not stop the workout timer.") {
        repository.stopWorkoutTimer(day)
    }

    internal fun saveWorkoutTiming(timing: WorkoutTiming, done: () -> Unit) = perform("Could not save the workout time.") {
        val end = timing.end
        require(end != null && end > timing.start) { "End time must be after start time." }
        repository.saveWorkoutTiming(timing)
        done()
    }

    internal fun deleteWorkoutTiming(day: LocalDate, done: () -> Unit) = perform("Could not remove the workout time.") {
        repository.deleteWorkoutTiming(day)
        done()
    }

    fun workoutComment(day: LocalDate) = repository.workoutComment(day)

    fun saveWorkoutComment(day: LocalDate, comment: String, done: () -> Unit) = perform {
        repository.saveWorkoutComment(day, comment)
        done()
    }

    fun exportWorkoutHistory(write: suspend (List<WorkoutExportRow>) -> Unit, done: (Int) -> Unit) =
        perform(failureMessage = "Could not export workout history. Choose a writable file and try again.") {
            val rows = repository.workoutExportRows()
            write(rows)
            done(rows.size)
        }

    internal fun exportMeasurements(write: suspend (List<MeasurementExportRow>) -> Unit, done: (Int) -> Unit) =
        perform(failureMessage = "Could not export measurements. Choose a writable file and try again.") {
            val rows = repository.measurementExportRows()
            write(rows)
            done(rows.size)
        }

    internal fun comparisonHistory(ids: List<String>): Flow<List<WorkoutSet>> =
        if (ids.isEmpty()) flowOf(emptyList()) else combine(ids.map(repository::history)) { histories ->
            histories.flatMap { it }
        }

    fun setsForDay(day: LocalDate) = repository.sets(day)

    fun moveWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>, includeTime: Boolean, includeComment: Boolean, done: (Int) -> Unit) = perform {
        done(repository.moveWorkout(source, destination, selectedIds, includeTime, includeComment))
    }

    fun copyWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>, settings: AppSettings, includeTime: Boolean, details: WorkoutCopyDetails, done: (Int) -> Unit) = perform {
        done(repository.copyWorkout(source, destination, selectedIds, settings, includeTime, details))
    }
    fun select(id: String) { saved["exercise"] = id }
    fun clearError() = operations.clearError()
    fun renameExerciseCategory(from: String, to: String, done: () -> Unit) = perform {
        repository.renameExerciseCategory(from, to)
        done()
    }

    fun setExerciseArchived(id: String, archived: Boolean, done: () -> Unit) = perform {
        repository.setExerciseArchived(id, archived)
        done()
    }

    fun updateExerciseDetails(exercise: Exercise, done: () -> Unit) = perform {
        repository.updateExerciseDetails(exercise.id, exercise.name, exercise.category)
        done()
    }

    fun addExercise(exercise: Exercise, done: () -> Unit) = perform {
        repository.saveExercise(exercise)
        select(exercise.id)
        done()
    }
    fun save(
        exercise: Exercise, set: WorkoutSet, settings: AppSettings = AppSettings(),
        onNewRecord: ((Int) -> Unit)? = null, done: () -> Unit
    ) = perform {
        require(validateSet(exercise, set)) { "Enter at least one positive value and keep all other values nonnegative." }
        val previous = if (onNewRecord != null && settings.trackPersonalRecords &&
            exercise.type == ExerciseType.WEIGHT_REPS && set.completed &&
            (set.reps ?: 0) > 0 && (set.weightKg ?: 0.0) > 0
        ) repository.history(exercise.id).first() else null
        val isRecord = previous?.let { history ->
            withContext(Dispatchers.Default) {
                exercisePersonalRecords(exercise, history.filterNot { it.id == set.id } + set)
                    .any { it.set.id == set.id && it.actualBest }
            }
        } == true
        repository.saveSet(set, settings)
        if (isRecord) onNewRecord?.invoke(requireNotNull(set.reps))
        done()
    }
    fun replaceExercise(day: LocalDate, exerciseId: String, replacementId: String, done: () -> Unit) = perform {
        repository.replaceWorkoutExercise(day, exerciseId, replacementId)
        done()
    }

    fun removeExercise(day: LocalDate, exerciseId: String, done: () -> Unit) = perform {
        repository.removeWorkoutExercise(day, exerciseId)
        done()
    }

    internal fun repMaxFavourites() = repository.repMaxFavourites()

    internal fun saveRepMaxFavourite(favourite: RepMaxFavourite, done: () -> Unit) =
        perform("Could not save the rep-max favourite.") { repository.saveRepMaxFavourite(favourite); done() }

    internal fun setDefaultRepMaxFavourite(id: String?) =
        perform("Could not update the default favourite.") { repository.setDefaultRepMaxFavourite(id) }

    internal fun deleteRepMaxFavourite(id: String) =
        perform("Could not delete the rep-max favourite.") { repository.deleteRepMaxFavourite(id) }

    internal fun repMaxRecords() = repository.repMaxRecords()

    internal fun exerciseGoals() = repository.exerciseGoals()
    internal fun exerciseGoalHistory() = repository.exerciseGoalHistory()

    internal fun saveExerciseGoal(goal: ExerciseGoal, done: () -> Unit) =
        perform(failureMessage = "Could not save the exercise goal.") {
            repository.saveExerciseGoal(goal)
            done()
        }

    internal fun swapExerciseGoals(id: String, otherId: String) = perform {
        repository.swapExerciseGoals(id, otherId)
    }

    internal fun deleteExerciseGoal(id: String, done: () -> Unit) =
        perform(failureMessage = "Could not delete the exercise goal.") {
            repository.deleteExerciseGoal(id)
            done()
        }

    fun delete(id: String) = perform { repository.deleteSet(id) }

    fun deleteWorkoutHistory(done: () -> Unit) = perform("Could not delete workout history.") {
        repository.deleteWorkoutHistory()
        done()
    }
    private fun perform(
        failureMessage: String = "Unable to save. Check for a duplicate exercise name and try again.",
        action: suspend () -> Unit
    ) {
        operations.run(viewModelScope, failureMessage, action)
    }
}
