package com.setly.fitness.feature.log

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.domain.Exercise
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
internal fun RestTimerBar(timer: RestTimerState, showReady: Boolean = false) {
    val state by timer.countdown.collectAsStateWithLifecycle()
    val deadline = state.deadline
    val paused = state.pausedMillis
    val ready = deadline == 0L && paused == 0L && !state.completed
    val statusMotion = Modifier.contentEntrance(when {
        ready -> "ready"
        state.completed -> "complete"
        paused > 0L -> "paused"
        else -> "running"
    })
    if (ready) {
        if (showReady) Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Rest timer · Ready", statusMotion.weight(1f), style = MaterialTheme.typography.titleSmall)
                Box(
                    Modifier
                        .fillMaxWidth(.3f)
                        .height(6.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Spacer(
                        Modifier
                            .size(6.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                }
            }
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
    val finished by remember(deadline, paused) { derivedStateOf { remaining == 0L } }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CountdownLabel({ remaining }, paused > 0L, statusMotion.weight(1f))
            if (!finished) {
                TextButton(onClick = if (paused > 0L) timer::resume else timer::pause) {
                    Text(if (paused > 0L) "Resume" else "Pause")
                }
            }
            TextButton(onClick = timer::stop) { Text(if (!finished) "Stop" else "Dismiss") }
        }
    }
}

@Composable
private fun CountdownLabel(remainingMillis: () -> Long, paused: Boolean, modifier: Modifier) {
    val seconds = (remainingMillis() + 999L) / 1000L
    val clock = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    val label = when {
        seconds == 0L -> "Rest complete"
        paused -> "Rest paused · $clock"
        else -> "Rest · $clock"
    }
    Text(label, modifier, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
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
