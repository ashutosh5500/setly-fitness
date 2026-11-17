package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.*
import java.util.UUID

@Composable
internal fun ExerciseDialog(onDismiss: () -> Unit, onSave: (Exercise) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(ExerciseType.WEIGHT_REPS.name) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("New exercise") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
            OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
            Text("Tracking type")
            ExerciseType.entries.forEach { option ->
                FilterChip(selected = type == option.name, onClick = { type = option.name }, label = { Text(option.title) })
            }
        }
    }, confirmButton = {
        TextButton(onClick = { onSave(Exercise(UUID.randomUUID().toString(), name.trim(), category.trim(), ExerciseType.valueOf(type))) },
            enabled = name.isNotBlank() && category.isNotBlank()) { Text("Create") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
internal fun HistoryChart(exercise: Exercise, history: List<WorkoutSet>) {
    var metricName by rememberSaveable(exercise.id) { mutableStateOf(exercise.type.fields.first().name) }
    val metric = LogField.valueOf(metricName)
    val points = remember(history, metric) {
        history.filter { it.completed }.groupBy { it.date }.toSortedMap()
            .mapNotNull { (date, sets) -> sets.mapNotNull { it.value(metric) }.maxOrNull()?.let { date to it } }
    }
    exercise.type.fields.forEach { field ->
        FilterChip(selected = field == metric, onClick = { metricName = field.name }, label = { Text(field.label) })
    }
    Text("Daily maximum · completed sets", style = MaterialTheme.typography.labelMedium)
    if (points.isEmpty()) Text("No records found for this exercise", Modifier.padding(vertical = 24.dp))
    else {
        val color = MaterialTheme.colorScheme.primary
        val min = points.minOf { it.second }
        val max = points.maxOf { it.second }
        Text("Range: $min – $max", Modifier.padding(vertical = 8.dp))
        Canvas(Modifier.fillMaxWidth().height(200.dp).padding(12.dp).semantics {
            contentDescription = "Daily maximum ${metric.label}: " + points.joinToString { "${it.first}: ${it.second}" }
        }) {
            val start = points.first().first.toEpochDay()
            val days = (points.last().first.toEpochDay() - start).coerceAtLeast(1)
            val offsets = points.map { (date, value) ->
                Offset(((date.toEpochDay() - start).toFloat() / days) * size.width,
                    if (max == min) size.height / 2 else size.height - ((value - min) / (max - min) * size.height).toFloat())
            }
            offsets.zipWithNext().forEach { (a, b) -> drawLine(color, a, b, strokeWidth = 4.dp.toPx()) }
            offsets.forEach { drawCircle(color, 4.dp.toPx(), it) }
        }
        Text("${points.first().first} — ${points.last().first}", style = MaterialTheme.typography.labelSmall)
    }
}

internal fun setDescription(exercise: Exercise?, set: WorkoutSet): String =
    exercise?.type?.fields?.joinToString(" · ") { field ->
        when (field) {
            LogField.WEIGHT -> "${set.weightKg} kgs"
            LogField.REPS -> "${set.reps} reps"
            LogField.DISTANCE -> "${set.distanceKm} km"
            LogField.TIME -> "${set.durationSeconds} seconds"
        }
    } ?: ""
