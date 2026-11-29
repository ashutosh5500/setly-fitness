package com.setly.fitness.feature.log

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.setly.fitness.data.PreparedWorkoutBackup
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.DriveWorkoutBackup
import com.setly.fitness.data.DriveSyncChoice
import com.setly.fitness.data.DriveSyncResult
import com.setly.fitness.data.runDriveSync
import com.setly.fitness.data.scheduleDriveSync
import com.setly.fitness.data.DriveBackupVersion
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
    private val backup: WorkoutBackup? = null,
    appContext: Context? = null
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

    private val _driveVersions = MutableStateFlow<List<DriveBackupVersion>?>(null)
    internal val driveVersions = _driveVersions.asStateFlow()
    private var driveRestoreToken: String? = null

    internal fun syncWithDrive(
        context: Context, token: String, choice: DriveSyncChoice, conflict: DriveSyncResult.Conflict?,
        done: (DriveSyncResult) -> Unit
    ) {
        val service = backup ?: return
        perform(failureMessage = "Could not sync with Google Drive. Check your account and connection.") {
            val result = runDriveSync(context, token, service, choice, conflict)
            if (result is DriveSyncResult.Synced) scheduleDriveSync(context)
            done(result)
        }
    }

    internal fun listDriveBackups(token: String) {
        if (backup == null) return
        perform(failureMessage = "Could not list Google Drive backups.") {
            cancelDriveBackupSelection()
            val versions = withContext(Dispatchers.IO) { DriveWorkoutBackup(token).listVersions() }
            require(versions.isNotEmpty()) { "No Setly backup was found in this Google account." }
            driveRestoreToken = token
            _driveVersions.value = versions
        }
    }

    internal fun inspectDriveBackup(file: DriveBackupVersion) {
        val service = backup ?: return
        val token = driveRestoreToken ?: return
        if (file !in _driveVersions.value.orEmpty()) return
        perform(failureMessage = "Could not read the selected Google Drive backup. Reconnect and try again.") {
            cancelDriveBackupSelection()
            _preparedBackup.value = null
            _preparedBackup.value = withContext(Dispatchers.IO) { DriveWorkoutBackup(token).download(file.id, service) }
        }
    }

    internal fun saveDriveBackupCopy(fileId: String, open: () -> OutputStream, done: () -> Unit) {
        perform(failureMessage = "Could not download this Google Drive backup.") {
            val token = driveRestoreToken
            require(token != null && _driveVersions.value.orEmpty().any { it.id == fileId }) {
                "Open Google Drive backups again and choose a snapshot."
            }
            withContext(Dispatchers.IO) { DriveWorkoutBackup(token).saveCopy(fileId, open) }
            done()
        }
    }

    internal fun deleteDriveBackupVersion(fileId: String, done: () -> Unit) {
        perform(failureMessage = "Could not delete this Google Drive backup.") {
            val token = driveRestoreToken
            require(token != null && _driveVersions.value.orEmpty().any { it.id == fileId }) {
                "Open Google Drive backups again and choose a snapshot."
            }
            withContext(Dispatchers.IO) { DriveWorkoutBackup(token).deleteVersion(fileId) }
            val remaining = _driveVersions.value.orEmpty().filterNot { it.id == fileId }
            if (remaining.isEmpty()) cancelDriveBackupSelection() else _driveVersions.value = remaining
            done()
        }
    }

    internal fun cancelDriveBackupSelection() {
        driveRestoreToken = null
        _driveVersions.value = null
    }

    fun cancelRestore() {
        if (!busy.value) _preparedBackup.value = null
    }

    fun restoreBackup(applyPreferences: Boolean, done: (Boolean) -> Unit) {
        val service = backup ?: return
        val snapshot = _preparedBackup.value ?: return
        perform(failureMessage = "Could not restore this backup. Your existing data was kept.") {
            _preparedBackup.value = null
            service.restore(snapshot)
            val preferencesApplied = if (!applyPreferences) true else try {
                service.restorePreferences(snapshot)
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            done(preferencesApplied)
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

    fun workoutCategories(category: String?, exerciseId: String?) = repository.workoutCategories(category, exerciseId)
    val sets = date.flatMapLatest { repository.sets(LocalDate.parse(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history = selectedId.flatMapLatest { repository.history(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()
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
        require(timing.end != null && timing.end > timing.start) { "End time must be after start time." }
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
