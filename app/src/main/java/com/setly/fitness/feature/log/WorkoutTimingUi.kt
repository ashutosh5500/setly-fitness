package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.WorkoutTiming
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun WorkoutElapsed(timing: WorkoutTiming, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        WorkoutElapsedText(timing)
    }
}

@Composable
private fun WorkoutElapsedText(timing: WorkoutTiming) {
    val elapsed by produceState(timing.elapsedSeconds(Instant.now()), timing) {
        value = timing.elapsedSeconds(Instant.now())
        if (timing.end == null) {
            while (true) {
                delay(1000)
                value = timing.elapsedSeconds(Instant.now())
            }
        }
    }
    val prefix = if (timing.end == null) "Workout in progress" else "Workout time"
    Text("$prefix · ${formatWorkoutDuration(elapsed)}")
}

private val timeEntryFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT)

@Composable
internal fun WorkoutTimingDialog(
    day: LocalDate,
    timing: WorkoutTiming?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onSave: (WorkoutTiming) -> Unit,
    onDelete: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val initialStart = timing?.start?.atZone(zone)?.format(timeEntryFormat).orEmpty()
    val initialEnd = timing?.end?.atZone(zone)?.format(timeEntryFormat).orEmpty()
    var startText by rememberSaveable(day, initialStart) { mutableStateOf(initialStart) }
    var endText by rememberSaveable(day, initialEnd) { mutableStateOf(initialEnd) }
    var confirmDelete by rememberSaveable(day) { mutableStateOf(false) }
    val running = timing != null && timing.end == null
    val start = if (startText == initialStart) timing?.start else parseWorkoutTime(startText, day, zone)
    val end = if (endText == initialEnd) timing?.end else parseWorkoutTime(endText, day, zone)

    val endIsTooEarly = start != null && end != null && end <= start

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text("Remove workout time?") },
            confirmButton = { TextButton(enabled = !busy, onClick = onDelete) { Text("Remove") } },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Workout time") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(day.toString())
                if (running) {
                    Text("Started $initialStart")
                    WorkoutElapsedText(timing)
                    Button(enabled = !busy, onClick = onStop) { Text("Stop timer") }
                } else {
                    OutlinedTextField(startText, { startText = it }, label = { Text("Start time") },
                        placeholder = { Text("HH:mm") }, singleLine = true, enabled = !busy,
                        isError = startText.isNotBlank() && start == null)
                    OutlinedTextField(endText, { endText = it }, label = { Text("End time") },
                        placeholder = { Text("HH:mm") }, singleLine = true, enabled = !busy,
                        isError = (endText.isNotBlank() && end == null) || endIsTooEarly,
                        supportingText = if (endIsTooEarly) ({ Text("End time must be after start time.") }) else null)
                    Text("Use HH:mm for this day or add YYYY-MM-DD before the time for another day.")
                    if (timing == null) Button(enabled = !busy, onClick = onStart) { Text("Start timer") }
                    else TextButton(enabled = !busy, onClick = { confirmDelete = true }) { Text("Remove time") }
                }
            }
        },
        confirmButton = {
            if (!running) TextButton(
                enabled = !busy && start != null && end != null && !endIsTooEarly,
                onClick = {
                    if (start != null && end != null && !endIsTooEarly) onSave(WorkoutTiming(day, start, end))
                }
            ) { Text("Save time") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Close") } }
    )
}

private fun parseWorkoutTime(text: String, day: LocalDate, zone: ZoneId): Instant? = runCatching {
    val input = text.trim()
    val local = if (' ' in input || 'T' in input) LocalDateTime.parse(input.replace(' ', 'T'))
        else day.atTime(LocalTime.parse(input))
    local.atZone(zone).toInstant()
}.getOrNull()

private fun formatWorkoutDuration(seconds: Long): String =
    String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60)
