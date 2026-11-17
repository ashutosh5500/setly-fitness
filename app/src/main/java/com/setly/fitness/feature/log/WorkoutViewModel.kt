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
    fun copyPreviousWorkout(done: (Int) -> Unit) = perform {
        done(repository.copyPreviousWorkout(LocalDate.parse(date.value)))
    }
    fun select(id: String) { saved["exercise"] = id }
    fun clearError() { _error.value = null }
    fun addExercise(exercise: Exercise, done: () -> Unit) = perform {
        repository.saveExercise(exercise)
        select(exercise.id)
        done()
    }
    fun save(exercise: Exercise, set: WorkoutSet, done: () -> Unit) = perform {
        require(validateSet(exercise, set)) { "Enter valid positive values. Weight may be zero." }
        repository.saveSet(set)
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
