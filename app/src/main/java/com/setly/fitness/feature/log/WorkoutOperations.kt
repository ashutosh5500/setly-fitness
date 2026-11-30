package com.setly.fitness.feature.log

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import dagger.hilt.android.scopes.ActivityRetainedScoped
import javax.inject.Inject

/** Serializes interactive writes, including restores that replace workout data. */
@ActivityRetainedScoped
internal class WorkoutOperations @Inject constructor() {
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun clearError() {
        _error.value = null
    }

    fun run(scope: CoroutineScope, failureMessage: String, action: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        scope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: IllegalArgumentException) {
                _error.value = failure.message ?: "Check the entered values."
            } catch (_: Exception) {
                _error.value = failureMessage
            } finally {
                _busy.value = false
            }
        }
    }
}
