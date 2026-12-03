package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.actualRepMaxes
import com.setly.fitness.domain.estimatedRepMaxes
import com.setly.fitness.domain.exercisePersonalRecords
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.weightUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

private enum class RecordPeriod(val label: String) {
    Workout("Workout"), Week("Week"), Month("Month"), Year("Year"), All("All"), Custom("Custom")
}

@Composable
internal fun ExerciseRecordsDialog(
    history: List<WorkoutSet>, exercise: Exercise, units: UnitSystem, workoutDate: LocalDate,
    firstDayOfWeek: DayOfWeek, estimatedRepLimit: Int?, onEstimatedRepLimit: (Int?) -> Unit,
    onDismiss: () -> Unit, embedded: Boolean = false, onOpenDay: (LocalDate) -> Unit
) {
    var estimated by rememberSaveable { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf(RecordPeriod.All) }
    var showPeriods by remember { mutableStateOf(false) }
    var editLimit by rememberSaveable { mutableStateOf(false) }
    var startText by rememberSaveable { mutableStateOf(workoutDate.toString()) }
    var endText by rememberSaveable { mutableStateOf(workoutDate.toString()) }
    val selectedRange = when (period) {
        RecordPeriod.Workout -> workoutDate..workoutDate
        RecordPeriod.Week -> workoutDate.with(TemporalAdjusters.previousOrSame(firstDayOfWeek)).let { it..it.plusDays(6) }
        RecordPeriod.Month -> YearMonth.from(workoutDate).let { it.atDay(1)..it.atEndOfMonth() }
        RecordPeriod.Year -> workoutDate.withDayOfYear(1)..workoutDate.withDayOfYear(workoutDate.lengthOfYear())
        RecordPeriod.All -> null
        RecordPeriod.Custom -> {
            val start = runCatching { LocalDate.parse(startText.trim()) }.getOrNull()
            val end = runCatching { LocalDate.parse(endText.trim()) }.getOrNull()
            if (start != null && end != null && start <= end) start..end else null
        }
    }
    val invalidRange = period == RecordPeriod.Custom && selectedRange == null
    val rows = remember(exercise, history, selectedRange, invalidRange, estimated, units, estimatedRepLimit) {
        val sets = when {
            invalidRange -> emptyList()
            selectedRange != null -> history.filter { it.date in selectedRange }
            else -> history
        }
        if (estimated) {
            val record = exercisePersonalRecords(exercise, sets, estimatedRepLimit).lastOrNull { it.estimatedBestKg != null }
            record?.let {
                estimatedRepMaxes(units.displayWeight(requireNotNull(it.estimatedBestKg))).map { (reps, weight) ->
                    Triple(it.set, "${reps}RM", weight)
                }
            }.orEmpty()
        } else {
            actualRepMaxes(exercise, sets).map { (reps, set) ->
                Triple(set, "${reps}RM", units.displayWeight(requireNotNull(set.weightKg)))
            }
        }
    }
    val content: @Composable () -> Unit = {
            Column {
                Row {
                    TextButton(onClick = { estimated = !estimated }) {
                        Text(if (estimated) "Estimated 1RM" else "Actual records")
                    }
                    Column {
                        TextButton(onClick = { showPeriods = true }) { Text("Period: ${period.label}") }
                        DropdownMenu(expanded = showPeriods, onDismissRequest = { showPeriods = false }) {
                            RecordPeriod.entries.forEach { option ->
                                DropdownMenuItem(text = { Text(option.label) }, onClick = {
                                    period = option
                                    showPeriods = false
                                })
                            }
                        }
                    }
                }
                if (period == RecordPeriod.Custom) {
                    OutlinedTextField(startText, { startText = it }, label = { Text("From (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(endText, { endText = it }, label = { Text("To (YYYY-MM-DD)") }, singleLine = true)
                } else if (selectedRange != null) {
                    Text("${selectedRange.start} to ${selectedRange.endInclusive}")
                }
                if (estimated) {
                    TextButton(onClick = { editLimit = true }) {
                        Text(estimatedRepLimit?.let { "Estimate from sets up to $it reps" } ?: "Estimated 1RM settings")
                    }
                }
                if (invalidRange) Text("Enter a valid date range.")
                else if (rows.isEmpty()) Text("No records for ${exercise.name}.")
                if (estimated && rows.isNotEmpty()) {
                    val best = rows.first().first
                    Text("Best set · ${setDescription(exercise, best, units)} · ${best.date}")
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (period == RecordPeriod.Custom) 200.dp else 320.dp)) {
                    items(rows, key = { (set, label) -> "${set.id}:$label" }) { (set, label, weight) ->
                        TextButton(onClick = { onOpenDay(set.date) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text("$label · ${editableNumber(weight)} ${units.weightUnit}")
                                if (estimated && rows.first().third > 0) {
                                    val percent = kotlin.math.round(weight / rows.first().third * 200) / 2
                                    Text("${editableNumber(percent)}% of estimated 1RM")
                                } else Text(set.date.toString())
                            }
                        }
                    }
                }
            }
    }
    if (embedded) content() else AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Personal records") },
        text = content,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
    if (editLimit) {
        var limit by rememberSaveable { mutableStateOf(estimatedRepLimit?.toString().orEmpty()) }
        val parsed = limit.trim().toIntOrNull()?.takeIf { it > 0 }
        AlertDialog(
            onDismissRequest = { editLimit = false },
            title = { Text("Estimated 1RM settings") },
            text = {
                OutlinedTextField(
                    value = limit, onValueChange = { limit = it },
                    label = { Text("Maximum reps") },
                    supportingText = { Text("Leave blank for no limit. A limit of 10–15 is recommended.") },
                    singleLine = true, isError = limit.isNotBlank() && parsed == null,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                    )
                )
            },
            confirmButton = {
                TextButton(enabled = limit.isBlank() || parsed != null, onClick = {
                    onEstimatedRepLimit(parsed)
                    editLimit = false
                }) { Text("Save limit") }
            },
            dismissButton = { TextButton(onClick = { editLimit = false }) { Text("Cancel") } }
        )
    }
}
