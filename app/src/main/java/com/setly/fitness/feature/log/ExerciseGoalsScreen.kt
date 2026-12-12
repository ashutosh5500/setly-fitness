package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseGoal
import com.setly.fitness.domain.ExerciseGoalMetric
import com.setly.fitness.domain.ExerciseGoalProgress
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.graphUnit
import com.setly.fitness.domain.settings.graphValue
import com.setly.fitness.domain.settings.storedDistance
import com.setly.fitness.domain.settings.storedWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

@Composable
internal fun ExerciseGoalsScreen(model: WorkoutViewModel, exercises: List<Exercise>, units: UnitSystem,
    busy: Boolean, onOpenWorkout: (LocalDate) -> Unit) {
    val goals by remember(model) { model.exerciseGoals() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val history by remember(model) { model.exerciseGoalHistory() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val byId = remember(exercises) { exercises.associateBy { it.id } }
    val today = LocalDate.now()
    val progress by produceState(emptyMap<String, ExerciseGoalProgress?>(), goals, history, byId, today) {
        value = withContext(Dispatchers.Default) {
            val byExercise = history.groupBy { it.exerciseId }
            goals.associate { goal ->
                goal.id to (byId[goal.exerciseId]?.let { goal.progressWithWorkout(it, byExercise[it.id].orEmpty(), today) })
            }
        }
    }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }

    var filterId by rememberSaveable { mutableStateOf<String?>(null) }
    var filterOpen by remember { mutableStateOf(false) }
    val goalExercises = goals.mapNotNull { byId[it.exerciseId] }.distinctBy { it.id }.sortedBy { it.name }
    val activeFilter = filterId?.takeIf { id -> goalExercises.any { it.id == id } }
    val visibleGoals = goals.filter { activeFilter == null || it.exerciseId == activeFilter }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Text(stringResource(R.string.workout_exercise_goals), Modifier.padding(vertical = 8.dp),
            style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        if (goals.isEmpty()) Text("No exercise goals yet.", Modifier.padding(top = 12.dp))
        if (goalExercises.size > 1) Box {
            TextButton(onClick = { filterOpen = true }, enabled = !busy) {
                Text("Exercise: ${byId[activeFilter]?.name ?: "All exercises"}")
            }
            DropdownMenu(expanded = filterOpen, onDismissRequest = { filterOpen = false }) {
                DropdownMenuItem(text = { Text("All exercises") }, onClick = { filterId = null; filterOpen = false })
                goalExercises.forEach { exercise ->
                    DropdownMenuItem(text = { Text(exercise.name) }, onClick = {
                        filterId = exercise.id
                        filterOpen = false
                    })
                }
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            itemsIndexed(visibleGoals, key = { _, goal -> goal.id }) { index, goal ->
                val result = progress[goal.id]
                val current = result?.value
                val metric = goal.metric.graphMetric
                val name = byId[goal.exerciseId]?.name.orEmpty()
                val goalLabel = goal.metric.label()
                Card(onClick = { editId = goal.id }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(goal.title.ifBlank { goalLabel }, style = MaterialTheme.typography.titleMedium)
                        Text(if (goal.title.isBlank()) name else "$name · $goalLabel")
                        Text(buildString {
                            if (current != null) append("${editableNumber(units.graphValue(metric, current))} / ")
                            append("${editableNumber(units.graphValue(metric, goal.target))} ${units.graphUnit(metric)}")
                            goal.minimumReps?.let { append(" for $it reps") }
                        }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                        goal.targetDate?.let { Text("Target date $it") }
                        if (current != null) {
                            LinearProgressIndicator(
                                progress = { (current / goal.target).coerceIn(0.0, 1.0).toFloat() },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (current >= goal.target) Text("Goal reached")
                            else if (goal.targetDate?.isBefore(today) == true) Text("Target date passed")
                        }
                        Row {
                            result?.date?.let { date ->
                                TextButton(onClick = { onOpenWorkout(date) }, enabled = !busy) { Text("Open workout") }
                            }
                            if (visibleGoals.size > 1) {
                                IconButton(onClick = { model.swapExerciseGoals(goal.id, visibleGoals[index - 1].id) },
                                    enabled = !busy && index > 0,
                                    modifier = Modifier.semantics { contentDescription = "Move goal up" }) { Text("↑") }
                                IconButton(onClick = { model.swapExerciseGoals(goal.id, visibleGoals[index + 1].id) },
                                    enabled = !busy && index < visibleGoals.lastIndex,
                                    modifier = Modifier.semantics { contentDescription = "Move goal down" }) { Text("↓") }
                            }
                        }
                    }
                }
            }
        }
        Button(onClick = { editId = "" }, enabled = !busy && exercises.any { !it.archived },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .heightIn(min = 56.dp),
            shape = MaterialTheme.shapes.large) { Text("New goal") }
    }

    val existing = goals.find { it.id == editId }
    if (editId == "" || existing != null) {
        ExerciseGoalDialog(
            exercises, existing, units, busy, onDismiss = { editId = null },
            onDelete = existing?.let { goal -> { editId = null; deleteId = goal.id } },
            onSave = { goal -> model.saveExerciseGoal(goal) { editId = null } }
        )
    }
    val deleting = goals.find { it.id == deleteId }
    if (deleting != null) AlertDialog(
        onDismissRequest = { if (!busy) deleteId = null },
        title = { Text("Delete exercise goal?") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                model.deleteExerciseGoal(deleting.id) { deleteId = null }
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { deleteId = null }, enabled = !busy) { Text("Cancel") } }
    )
}

@Composable
private fun ExerciseGoalDialog(
    exercises: List<Exercise>, existing: ExerciseGoal?, units: UnitSystem, busy: Boolean,
    onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (ExerciseGoal) -> Unit
) {
    val available = remember(exercises, existing) { exercises.filter { !it.archived || it.id == existing?.exerciseId } }
    var exerciseId by rememberSaveable { mutableStateOf(existing?.exerciseId ?: available.firstOrNull()?.id) }
    val exercise = available.find { it.id == exerciseId }
    val metrics = ExerciseGoalMetric.entries.filter { exercise != null && it.supports(exercise.type) }
    var selectedMetric by rememberSaveable { mutableStateOf(existing?.metric) }
    val metric = selectedMetric?.takeIf { it in metrics } ?: metrics.firstOrNull()
    var target by rememberSaveable {
        mutableStateOf(existing?.let { editableNumber(units.graphValue(it.metric.graphMetric, it.target)) }.orEmpty())
    }
    var reps by rememberSaveable { mutableStateOf(existing?.minimumReps?.toString().orEmpty()) }
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var start by rememberSaveable { mutableStateOf(existing?.startDate?.toString().orEmpty()) }
    var end by rememberSaveable { mutableStateOf(existing?.targetDate?.toString().orEmpty()) }
    val from = runCatching { LocalDate.parse(start.trim()) }.getOrNull()
    val until = runCatching { LocalDate.parse(end.trim()) }.getOrNull()
    val input = target.trim().replace(',', '.').toDoubleOrNull()
    val graph = metric?.graphMetric
    val needsReps = metric == ExerciseGoalMetric.WEIGHT_AND_REPS
    val repCount = reps.trim().toIntOrNull()?.takeIf { it > 0 }
    val wholeNumber = graph?.unit == "reps" || graph?.unit == "seconds"
    val stored = input?.let {
        when (graph?.unit) {
            "kgs", "kg·reps" -> units.storedWeight(it)
            "km" -> units.storedDistance(it)
            else -> it
        }
    }
    val valid = exercise != null && metric != null && stored != null && stored.isFinite() && stored > 0 &&
        (!wholeNumber || stored % 1.0 == 0.0) && (!needsReps || repCount != null) &&
        (start.isBlank() || from != null) && (end.isBlank() || until != null) &&
        (from == null || until == null || from <= until)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (existing == null) "New exercise goal" else "Edit exercise goal") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GoalChoice("Exercise", exercise?.name, available, { it.name }, !busy) {
                    exerciseId = it.id
                    selectedMetric = null
                    target = ""
                }
                GoalChoice("Measure", metric?.label(), metrics, { it.label() }, !busy) {
                    selectedMetric = it
                    if (it != metric) target = ""
                }
                OutlinedTextField(target, { target = it }, label = {
                    Text(graph?.let { "Target (${units.graphUnit(it)})" } ?: "Target")
                }, singleLine = true, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = if (wholeNumber) KeyboardType.Number else KeyboardType.Decimal))
                if (needsReps) OutlinedTextField(reps, { reps = it }, label = { Text("Minimum reps") },
                    singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(title, { title = it }, label = { Text("Title (optional)") }, singleLine = true, enabled = !busy)
                OutlinedTextField(start, { start = it }, label = { Text("Start date (optional)") },
                    placeholder = { Text("YYYY-MM-DD") }, singleLine = true, enabled = !busy,
                    isError = start.isNotBlank() && from == null)
                OutlinedTextField(end, { end = it }, label = { Text("Target date (optional)") },
                    placeholder = { Text("YYYY-MM-DD") }, singleLine = true, enabled = !busy,
                    isError = (end.isNotBlank() && until == null) || (from != null && until != null && from > until))
                if (onDelete != null) TextButton(onClick = onDelete, enabled = !busy) { Text("Delete goal") }
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !busy, onClick = {
                val id = exercise?.id ?: return@TextButton
                val measure = metric ?: return@TextButton
                val value = stored ?: return@TextButton
                onSave(ExerciseGoal(id, measure, value, from, until, repCount.takeIf { needsReps },
                    title.trim(), existing?.id ?: UUID.randomUUID().toString()))
            }) { Text("Save goal") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } }
    )
}

@Composable
private fun <T> GoalChoice(
    label: String, current: String?, options: List<T>, title: (T) -> String, enabled: Boolean, onSelect: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, enabled = enabled && options.isNotEmpty()) {
            Text(current ?: label)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (option in options) DropdownMenuItem(text = { Text(title(option)) }, onClick = {
                open = false
                onSelect(option)
            })
        }
    }
}

private fun ExerciseGoalMetric.label(): String = when {
    this == ExerciseGoalMetric.WEIGHT_AND_REPS -> "Weight and reps"
    cumulative -> "Total ${graphMetric.title.removePrefix("Workout ").lowercase()}"
    name.startsWith("MAX_WORKOUT_") -> "Best ${graphMetric.title.lowercase()}"
    else -> graphMetric.title
}
