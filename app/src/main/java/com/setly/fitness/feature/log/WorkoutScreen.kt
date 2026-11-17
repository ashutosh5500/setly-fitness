package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.domain.*
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(model: WorkoutViewModel) {
    val exercises by model.exercises.collectAsStateWithLifecycle()
    val sets by model.sets.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val date by model.date.collectAsStateWithLifecycle()
    val selectedId by model.selectedId.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val selected = exercises.find { it.id == selectedId } ?: exercises.firstOrNull()
    var tab by rememberSaveable { mutableStateOf(0) }
    var choose by rememberSaveable { mutableStateOf(false) }
    var create by rememberSaveable { mutableStateOf(false) }
    var editor by remember { mutableStateOf<WorkoutSet?>(null) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<WorkoutSet?>(null) }
    LaunchedEffect(selected?.id) { selected?.let { model.select(it.id) } }

    Scaffold(topBar = { TopAppBar(title = { Text("Setly") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { model.moveDate(-1) }) { Text("Previous") }
                TextButton(onClick = model::today) { Text(date) }
                TextButton(onClick = { model.moveDate(1) }) { Text("Next") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { choose = true }, modifier = Modifier.weight(1f)) {
                    Text(selected?.name ?: "Select exercise")
                }
                TextButton(onClick = { create = true }) { Text("New") }
            }
            selected?.let { Text(it.category, style = MaterialTheme.typography.labelMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Workout") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("History & chart") })
            }
            if (tab == 0) {
                Button(onClick = { editor = null; editing = true }, enabled = selected != null,
                    modifier = Modifier.fillMaxWidth()) { Text("Add set") }
                if (sets.isEmpty()) {
                    Text("No sets logged for this date. Choose an exercise and add your first set.",
                        modifier = Modifier.padding(vertical = 24.dp))
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sets, key = { it.id }) { set ->
                        val exercise = exercises.find { it.id == set.exerciseId }
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(exercise?.name ?: "Exercise", style = MaterialTheme.typography.titleMedium)
                                Text(setDescription(exercise, set))
                                if (set.note.isNotBlank()) Text(set.note)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Checkbox(checked = set.completed, onCheckedChange = { checked ->
                                        exercise?.let { model.save(it, set.copy(completed = checked)) {} }
                                    })
                                    TextButton(onClick = {
                                        exercise?.let { model.select(it.id) }
                                        editor = set; editing = true
                                    }) { Text("Edit") }
                                    TextButton(onClick = { deleting = set }) { Text("Delete") }
                                }
                            }
                        }
                    }
                }
            } else {
                HistoryChart(selected, history)
            }
        }
    }
    if (choose) {
        var search by rememberSaveable { mutableStateOf("") }
        AlertDialog(onDismissRequest = { choose = false }, title = { Text("Exercises") },
            text = {
                Column {
                    OutlinedTextField(search, { search = it }, label = { Text("Search") })
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(exercises.filter { it.name.contains(search, true) || it.category.contains(search, true) }, key = { it.id }) { exercise ->
                            TextButton(onClick = { model.select(exercise.id); choose = false }) {
                                Text("${exercise.name} · ${exercise.category}")
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { choose = false }) { Text("Close") } })
    }
    if (create) ExerciseDialog(onDismiss = { create = false }, onSave = { model.addExercise(it) { create = false } })
    if (editing && selected != null) SetDialog(selected, editor, LocalDate.parse(date),
        onDismiss = { editing = false }, onSave = { model.save(selected, it) { editing = false } })
    deleting?.let { set ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete this set?") },
            text = { Text("This set will be removed from your workout and chart.") },
            confirmButton = { TextButton(onClick = { model.delete(set.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } })
    }
    error?.let {
        AlertDialog(onDismissRequest = model::clearError, title = { Text("Unable to save") },
            text = { Text(it) }, confirmButton = { TextButton(onClick = model::clearError) { Text("OK") } })
    }
}

@Composable
private fun ExerciseDialog(onDismiss: () -> Unit, onSave: (Exercise) -> Unit) {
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
private fun SetDialog(exercise: Exercise, original: WorkoutSet?, date: LocalDate,
    onDismiss: () -> Unit, onSave: (WorkoutSet) -> Unit) {
    var weight by rememberSaveable { mutableStateOf(original?.weightKg?.toString() ?: "") }
    var reps by rememberSaveable { mutableStateOf(original?.reps?.toString() ?: "") }
    var distance by rememberSaveable { mutableStateOf(original?.distanceKm?.toString() ?: "") }
    var seconds by rememberSaveable { mutableStateOf(original?.durationSeconds?.toString() ?: "") }
    var note by rememberSaveable { mutableStateOf(original?.note ?: "") }
    val candidate = WorkoutSet(original?.id ?: UUID.randomUUID().toString(), exercise.id, original?.date ?: date,
        weight.replace(',', '.').toDoubleOrNull(), reps.toIntOrNull(), distance.replace(',', '.').toDoubleOrNull(),
        seconds.toIntOrNull(), note, original?.completed ?: true, original?.createdAt ?: System.currentTimeMillis())
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (original == null) "Add set" else "Edit set") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(exercise.name)
                exercise.type.fields.forEach { field ->
                    val value = when (field) { LogField.WEIGHT -> weight; LogField.REPS -> reps; LogField.DISTANCE -> distance; LogField.TIME -> seconds }
                    OutlinedTextField(value, { input ->
                        when (field) { LogField.WEIGHT -> weight = input; LogField.REPS -> reps = input; LogField.DISTANCE -> distance = input; LogField.TIME -> seconds = input }
                    }, label = { Text(field.label) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (field == LogField.REPS || field == LogField.TIME) KeyboardType.Number else KeyboardType.Decimal))
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") })
            }
        }, confirmButton = {
            TextButton(onClick = { onSave(candidate) }, enabled = validateSet(exercise, candidate)) { Text("Save") }
        }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun HistoryChart(exercise: Exercise?, history: List<WorkoutSet>) {
    val fields = exercise?.type?.fields.orEmpty()
    var metricName by rememberSaveable(exercise?.id) { mutableStateOf(fields.firstOrNull()?.name ?: LogField.WEIGHT.name) }
    val metric = LogField.valueOf(metricName)
    val points = history.filter { it.completed }.groupBy { it.date }.toSortedMap()
        .mapNotNull { (date, sets) -> sets.mapNotNull { it.value(metric) }.maxOrNull()?.let { date to it } }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fields.forEach { field ->
            FilterChip(selected = field == metric, onClick = { metricName = field.name }, label = { Text(field.label) })
        }
    }
    Text("Daily maximum · completed sets", style = MaterialTheme.typography.labelMedium)
    if (points.isEmpty()) Text("Complete a set to see your progress.", Modifier.padding(vertical = 24.dp))
    else {
        val color = MaterialTheme.colorScheme.primary
        val min = points.minOf { it.second }
        val max = points.maxOf { it.second }
        Text("Range: $min – $max", Modifier.padding(vertical = 8.dp))
        Canvas(Modifier.fillMaxWidth().height(160.dp).padding(12.dp).semantics {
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
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
        items(history.asReversed(), key = { it.id }) { set ->
            ListItem(headlineContent = { Text(setDescription(exercise, set)) },
                supportingContent = { Text("${set.date}${if (set.completed) "" else " · incomplete"}${if (set.note.isBlank()) "" else " · ${set.note}"}") })
        }
    }
}

private fun setDescription(exercise: Exercise?, set: WorkoutSet): String =
    exercise?.type?.fields?.joinToString(" · ") { field ->
        when (field) {
            LogField.WEIGHT -> "${set.weightKg} kg"
            LogField.REPS -> "${set.reps} reps"
            LogField.DISTANCE -> "${set.distanceKm} km"
            LogField.TIME -> "${set.durationSeconds} seconds"
        }
    } ?: ""
