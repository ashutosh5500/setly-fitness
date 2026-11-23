package com.setly.fitness.feature.log

import android.os.SystemClock
import androidx.compose.foundation.layout.*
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
internal fun RestTimerBar(timer: RestTimerState) {
    val deadline by timer.deadline.collectAsStateWithLifecycle()
    val paused by timer.paused.collectAsStateWithLifecycle()
    if (deadline == 0L && paused == 0L) return

    val remaining by produceState(initialValue = timeRemaining(deadline, paused), deadline, paused) {
        do {
            value = timeRemaining(deadline, paused)
            if (deadline == 0L || value == 0L) break
            delay(200)
        } while (true)
    }
    val seconds = (remaining + 999L) / 1000L
    val clock = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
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
internal fun RestTimerDialog(timer: RestTimerState, onDismiss: () -> Unit) {
    val duration by timer.duration.collectAsStateWithLifecycle()
    val automatic by timer.automatic.collectAsStateWithLifecycle()
    var seconds by rememberSaveable { mutableStateOf(duration.toString()) }
    var autoStart by rememberSaveable { mutableStateOf(automatic) }
    val value = seconds.trim().toIntOrNull()?.takeIf { it in 1..3600 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rest timer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = seconds,
                    onValueChange = { seconds = it },
                    label = { Text("Seconds (1–3600)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Start after logging a set", Modifier.weight(1f))
                    Switch(
                        checked = autoStart,
                        onCheckedChange = { autoStart = it },
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = value != null, onClick = {
                value?.let { timer.configure(it, autoStart) }
                timer.start()
                onDismiss()
            }) { Text("Start timer") }
        },
        dismissButton = {
            TextButton(enabled = value != null, onClick = {
                value?.let { timer.configure(it, autoStart) }
                onDismiss()
            }) { Text("Save settings") }
        }
    )
}
