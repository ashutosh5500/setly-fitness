package com.setly.fitness.feature.log

import androidx.lifecycle.SavedStateHandle
import com.setly.fitness.data.PreparedWorkoutBackup
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.DriveWorkoutBackup
import com.setly.fitness.data.FitNotesImport
import com.setly.fitness.data.readFitNotesFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.setly.fitness.domain.*
import com.setly.fitness.domain.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WorkoutViewModel(
    private val repository: WorkoutRepository,
    private val saved: SavedStateHandle,
    private val backup: WorkoutBackup? = null
) : ViewModel() {
    val supportsBackup: Boolean get() = backup != null
    private val _preparedBackup = MutableStateFlow<PreparedWorkoutBackup?>(null)
    internal val preparedBackup = _preparedBackup.asStateFlow()

    private val _fitNotesPreview = MutableStateFlow<FitNotesImport?>(null)
    internal val fitNotesPreview = _fitNotesPreview.asStateFlow()

    fun inspectFitNotesFile(cacheDir: File, open: () -> InputStream) = perform(
        failureMessage = "Could not read this FitNotes file."
    ) {
        _fitNotesPreview.value = null
        _fitNotesPreview.value = withContext(Dispatchers.IO) { open().use { readFitNotesFile(it, cacheDir) } }
    }

    fun cancelFitNotesImport() {
        if (!busy.value) _fitNotesPreview.value = null
    }

    fun importFitNotesFile(done: (FitNotesImportResult) -> Unit) {
        val rows = _fitNotesPreview.value ?: return
        perform(failureMessage = "Could not import this FitNotes file. Existing data was kept.") {
            _fitNotesPreview.value = null
            done(when (rows) {
                is FitNotesImport.Workouts -> repository.importFitNotesSets(rows.rows)
                is FitNotesImport.Measurements -> repository.importFitNotesMeasurements(rows.rows)
                is FitNotesImport.Backup -> repository.importFitNotesBackup(rows.data)
            })
        }
    }

    fun saveBackup(open: () -> OutputStream, done: () -> Unit) {
        val service = backup ?: return
        perform(failureMessage = "Could not save the backup. Choose a writable file and try again.") {
            service.export(open)
            done()
        }
    }

    fun inspectBackup(open: () -> InputStream) {
        val service = backup ?: return
        perform(failureMessage = "This file could not be read as a Setly backup.") {
            _preparedBackup.value = null
            _preparedBackup.value = service.inspect(open)
        }
    }

    internal fun saveDriveBackup(token: String, done: suspend (String) -> Unit) {
        val service = backup ?: return
        perform(failureMessage = "Could not save to Google Drive. Check your connection and try again.") {
            val fileId = withContext(Dispatchers.IO) { DriveWorkoutBackup(token).upload(service) }
            done(fileId)
        }
    }

    internal fun inspectDriveBackup(token: String) {
        val service = backup ?: return
        perform(failureMessage = "Could not read the latest Google Drive backup.") {
            _preparedBackup.value = null
            _preparedBackup.value = withContext(Dispatchers.IO) { DriveWorkoutBackup(token).downloadLatest(service) }
        }
    }

    fun cancelRestore() {
        if (!busy.value) _preparedBackup.value = null
    }

    fun restoreBackup(done: () -> Unit) {
        val service = backup ?: return
        val snapshot = _preparedBackup.value ?: return
        perform(failureMessage = "Could not restore this backup. Your existing data was kept.") {
            _preparedBackup.value = null
            service.restore(snapshot)
            done()
        }
    }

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

    fun saveMeasurement(entry: MeasurementEntry, editing: Boolean, done: () -> Unit) = perform {
        repository.saveMeasurement(entry, editing)
        done()
    }

    fun deleteMeasurement(id: String, done: () -> Unit) = perform {
        repository.deleteMeasurement(id)
        done()
    }

    val routines = repository.routines().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    internal val restTimer = RestTimerState(saved)

    fun saveRoutine(id: String, name: String, done: () -> Unit) = perform {
        repository.saveRoutine(id, name)
        done()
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

    fun startRoutineDay(dayId: String, day: LocalDate, mode: RoutineStartMode, done: (String) -> Unit) = perform {
        val firstExercise = repository.startRoutineDay(dayId, day, mode)
        done(firstExercise)
    }

    fun trainingTotals(start: LocalDate?, end: LocalDate, category: String?, exerciseId: String?) =
        repository.trainingTotals(start, end, category, exerciseId)

    fun workoutDates(category: String?, exerciseId: String?) = repository.workoutDates(category, exerciseId)
    val sets = date.flatMapLatest { repository.sets(LocalDate.parse(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history = selectedId.flatMapLatest { repository.history(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()
    init { perform { repository.initialize() } }
    fun moveDate(days: Long) { saved["date"] = LocalDate.parse(date.value).plusDays(days).toString() }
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

    fun setsForDay(day: LocalDate) = repository.sets(day)

    fun moveWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>, done: (Int) -> Unit) = perform {
        done(repository.moveWorkout(source, destination, selectedIds))
    }

    fun copyWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>, settings: AppSettings, done: (Int) -> Unit) = perform {
        done(repository.copyWorkout(source, destination, selectedIds, settings))
    }
    fun select(id: String) { saved["exercise"] = id }
    fun clearError() { _error.value = null }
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
    fun save(exercise: Exercise, set: WorkoutSet, settings: AppSettings = AppSettings(), done: () -> Unit) = perform {
        require(validateSet(exercise, set)) { "Enter at least one positive value and keep all other values nonnegative." }
        repository.saveSet(set, settings)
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

    internal fun deleteExerciseGoal(id: String, done: () -> Unit) =
        perform(failureMessage = "Could not delete the exercise goal.") {
            repository.deleteExerciseGoal(id)
            done()
        }

    fun delete(id: String) = perform { repository.deleteSet(id) }
    private fun perform(
        failureMessage: String = "Unable to save. Check for a duplicate exercise name and try again.",
        action: suspend () -> Unit
    ) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: IllegalArgumentException) { _error.value = e.message ?: "Check the entered values." }
            catch (_: Exception) { _error.value = failureMessage }
            finally { _busy.value = false }
        }
    }
}
