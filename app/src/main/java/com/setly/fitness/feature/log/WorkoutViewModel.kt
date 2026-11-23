package com.setly.fitness.feature.log

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.setly.fitness.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WorkoutViewModel(private val repository: WorkoutRepository, private val saved: SavedStateHandle) : ViewModel() {
    val date = saved.getStateFlow("date", LocalDate.now().toString())
    val selectedId = saved.getStateFlow("exercise", "")
    val exercises = repository.exercises().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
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
    fun workoutComment(day: LocalDate) = repository.workoutComment(day)

    fun saveWorkoutComment(day: LocalDate, comment: String, done: () -> Unit) = perform {
        repository.saveWorkoutComment(day, comment)
        done()
    }

    fun setsForDay(day: LocalDate) = repository.sets(day)

    fun moveWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>, done: (Int) -> Unit) = perform {
        done(repository.moveWorkout(source, destination, selectedIds))
    }

    fun copyWorkout(source: LocalDate, destination: LocalDate, selectedIds: Set<String>, done: (Int) -> Unit) = perform {
        done(repository.copyWorkout(source, destination, selectedIds))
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
    fun save(exercise: Exercise, set: WorkoutSet, done: () -> Unit) = perform {
        require(validateSet(exercise, set)) { "Enter at least one positive value and keep all other values nonnegative." }
        repository.saveSet(set)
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

    fun delete(id: String) = perform { repository.deleteSet(id) }
    private fun perform(action: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: IllegalArgumentException) { _error.value = e.message ?: "Check the entered values." }
            catch (_: Exception) { _error.value = "Unable to save. Check for a duplicate exercise name and try again." }
            finally { _busy.value = false }
        }
    }
}
