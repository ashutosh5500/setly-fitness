package com.setly.fitness.feature.log

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.setly.fitness.domain.Exercise
import kotlin.math.roundToInt
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

@Composable
internal fun RestTimerBar(timer: RestTimerState, showReady: Boolean = false) {
    val state by timer.countdown.collectAsStateWithLifecycle()
    val deadline = state.deadline
    val paused = state.pausedMillis
    if (deadline == 0L && paused == 0L && !state.completed) {
        if (showReady) Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
            Text("Rest timer · Ready", Modifier.fillMaxWidth().padding(12.dp),
                style = MaterialTheme.typography.titleSmall)
        }
        return
    }

    val remaining by produceState(initialValue = timeRemaining(deadline, paused), deadline, paused) {
        do {
            value = timeRemaining(deadline, paused)
            if (deadline == 0L || value == 0L) break
            delay(200)
        } while (true)
    }
    val seconds = (remaining + 999L) / 1000L
    val clock = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when {
                    remaining == 0L -> "Rest complete"
                    paused > 0L -> "Rest paused · $clock"
                    else -> "Rest · $clock"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall
            )
            if (remaining > 0L) {
                TextButton(onClick = if (paused > 0L) timer::resume else timer::pause) {
                    Text(if (paused > 0L) "Resume" else "Pause")
                }
            }
            TextButton(onClick = timer::stop) { Text(if (remaining > 0L) "Stop" else "Dismiss") }
        }
    }
}

private fun timeRemaining(deadline: Long, paused: Long): Long =
    if (paused > 0L) paused else (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)

@Composable
internal fun RestTimerDialog(
    timer: RestTimerState,
    exercise: Exercise?,
    onNotificationsRequested: () -> Unit,
    onDismiss: () -> Unit
) {
    val settings by timer.settings.collectAsStateWithLifecycle()
    val exerciseId = exercise?.id
    var customDuration by rememberSaveable(exerciseId) {
        mutableStateOf(exerciseId != null && timer.hasExerciseDuration(exerciseId))
    }
    var seconds by rememberSaveable(exerciseId) { mutableStateOf(timer.duration(exerciseId).toString()) }
    var automatic by rememberSaveable { mutableStateOf(settings.automatic) }
    var sound by rememberSaveable { mutableStateOf(settings.sound) }
    var vibrate by rememberSaveable { mutableStateOf(settings.vibrate) }
    var volume by rememberSaveable { mutableIntStateOf(settings.volume) }
    val value = seconds.trim().toIntOrNull()?.takeIf { it in 1..3600 }
    fun save(): Boolean {
        val duration = value ?: return false
        val newlyAutomatic = automatic && !settings.automatic
        timer.configure(RestTimerSettings(duration, automatic, sound, vibrate, volume), exerciseId, customDuration)
        return newlyAutomatic
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rest timer") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (exercise != null) {
                    Text(exercise.name, style = MaterialTheme.typography.titleSmall)
                    RestTimerToggle("Use an exercise-specific duration", customDuration) {
                        customDuration = it
                        if (!it) seconds = settings.seconds.toString()
                    }
                }
                OutlinedTextField(
                    value = seconds,
                    onValueChange = { seconds = it },
                    label = { Text("Seconds (1–3600)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    enabled = exercise == null || customDuration,
                    singleLine = true
                )
                RestTimerToggle("Start after logging a set", automatic) { automatic = it }
                RestTimerToggle("Play sound", sound) { sound = it }
                if (sound) {
                    Text("Alert volume: $volume%")
                    Slider(value = volume.toFloat(), onValueChange = { volume = it.roundToInt() },
                        valueRange = 0f..100f)
                }
                RestTimerToggle("Vibrate", vibrate) { vibrate = it }
            }
        },
        confirmButton = {
            TextButton(enabled = value != null, onClick = {
                save()
                timer.start(exerciseId)
                onDismiss()
                onNotificationsRequested()
            }) { Text("Start timer") }
        },
        dismissButton = {
            TextButton(enabled = value != null, onClick = {
                val newlyAutomatic = save()
                onDismiss()
                if (newlyAutomatic) onNotificationsRequested()
            }) { Text("Save settings") }
        }
    )
}

@Composable
private fun RestTimerToggle(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChanged, modifier = Modifier.padding(start = 8.dp))
    }
}
