package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.domain.*
import com.setly.fitness.domain.settings.*
import java.time.LocalDate
import java.util.UUID

@Composable
internal fun RoutineScreen(
    model: WorkoutViewModel,
    date: LocalDate,
    exercises: List<Exercise>,
    units: UnitSystem,
    busy: Boolean,
    routineId: String?,
    dayId: String?,
    onRoutine: (String?) -> Unit,
    onDay: (String?) -> Unit,
    onOpenExercise: (String) -> Unit
) {
    val routines by model.routines.collectAsStateWithLifecycle()
    val routine = routines.find { it.id == routineId }
    val day = routine?.days?.find { it.id == dayId }
    val byId = remember(exercises) { exercises.associateBy { it.id } }
    var dialog by rememberSaveable(routineId, dayId) { mutableStateOf<String?>(null) }
    var editingExerciseId by rememberSaveable(dayId) { mutableStateOf<String?>(null) }
    val close = { dialog = null }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (routineId == null) {
            Button(onClick = { dialog = "newRoutine" }, enabled = !busy) { Text("New routine") }
            if (routines.isEmpty()) Text("No routines yet. Create one to plan your workouts.", Modifier.padding(vertical = 16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(routines, key = { _, item -> item.id }) { _, item ->
                    RoutineLink(item.name, "${item.days.size} workout days", onClick = { onRoutine(item.id) })
                }
            }
        } else if (routine != null && dayId == null) {
            Text(routine.name, style = MaterialTheme.typography.headlineSmall)
            Row {
                TextButton(onClick = { dialog = "renameRoutine" }, enabled = !busy) { Text("Rename") }
                TextButton(onClick = { dialog = "deleteRoutine" }, enabled = !busy) { Text("Delete routine") }
            }
            Button(onClick = { dialog = "newDay" }, enabled = !busy) { Text("Add workout day") }
            if (routine.days.isEmpty()) Text("Add a day to start planning exercises.", Modifier.padding(vertical = 16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(routine.days, key = { _, item -> item.id }) { index, item ->
                    RoutineOrderRow(
                        name = item.name,
                        index = index,
                        size = routine.days.size,
                        busy = busy,
                        onMove = { model.moveRoutineDay(routine.id, item.id, it) }
                    ) {
                        RoutineLink(item.name, "${item.exercises.size} exercises", onClick = { onDay(item.id) })
                    }
                }
            }
        } else if (day != null) {
            Text(day.name, style = MaterialTheme.typography.headlineSmall)
            Row {
                TextButton(onClick = { dialog = "renameDay" }, enabled = !busy) { Text("Rename") }
                TextButton(onClick = { dialog = "deleteDay" }, enabled = !busy) { Text("Delete day") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { dialog = "chooseExercise" }, enabled = !busy) { Text("Add exercise") }
                Button(onClick = { dialog = "start" }, enabled = !busy && day.exercises.isNotEmpty()) {
                    Text("Start routine")
                }
            }
            if (day.exercises.isEmpty()) Text("Add exercises and set targets for this day.", Modifier.padding(vertical = 16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(day.exercises, key = { _, item -> item.id }) { index, item ->
                    val exercise = byId[item.exerciseId]
                    val name = exercise?.name ?: "Exercise"
                    RoutineOrderRow(name, index, day.exercises.size, busy, { model.moveRoutineExercise(day.id, item.id, it) }) {
                        RoutineLink(
                            name,
                            if (exercise?.archived == true) "${item.setCount} planned sets · Hidden"
                            else "${item.setCount} planned sets",
                            enabled = !busy && exercise != null,
                            onClick = {
                                editingExerciseId = item.exerciseId
                                dialog = "editExercise"
                            }
                        )
                    }
                }
            }
        }
    }

    when (dialog) {
        "newRoutine", "renameRoutine" -> {
            val editing = dialog == "renameRoutine"
            RoutineNameDialog(if (editing) "Rename routine" else "New routine", if (editing) routine?.name.orEmpty() else "", busy, close) { name ->
                val id = if (editing) routine?.id else UUID.randomUUID().toString()
                if (id != null) model.saveRoutine(id, name) { close(); onRoutine(id) }
            }
        }
        "newDay", "renameDay" -> if (routine != null) {
            val editing = dialog == "renameDay"
            RoutineNameDialog(if (editing) "Rename workout day" else "Add workout day", if (editing) day?.name.orEmpty() else "", busy, close) { name ->
                val id = if (editing) day?.id else UUID.randomUUID().toString()
                if (id != null) model.saveRoutineDay(routine.id, id, name) { close(); onDay(id) }
            }
        }
        "deleteRoutine" -> if (routine != null) {
            RoutineDeleteDialog("Delete ${routine.name}?", busy, close) {
                model.deleteRoutine(routine.id) { close(); onRoutine(null) }
            }
        }
        "deleteDay" -> if (day != null) {
            RoutineDeleteDialog("Delete ${day.name}?", busy, close) {
                model.deleteRoutineDay(day.id) { close(); onDay(null) }
            }
        }
        "chooseExercise" -> if (day != null) {
            var search by rememberSaveable { mutableStateOf("") }
            val used = day.exercises.map { it.exerciseId }.toSet()
            AlertDialog(
                onDismissRequest = close,
                title = { Text("Add exercise") },
                text = {
                    Box(Modifier.heightIn(max = 360.dp)) {
                        ExerciseLibrary(exercises.filter { !it.archived && it.id !in used }, "", search, { search = it }, {},
                            browseCategories = false) {
                            editingExerciseId = it.id
                            dialog = "editExercise"
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = close) { Text("Cancel") } }
            )
        }
        "editExercise" -> if (day != null) {
            val exercise = byId[editingExerciseId]
            val item = day.exercises.find { it.exerciseId == exercise?.id }
            if (exercise != null) RoutineTargetDialog(
                exercise, item, units, busy, close,
                onRemove = item?.let { { dialog = "deleteExercise" } }
            ) { entry ->
                model.saveRoutineExercise(day.id, entry, close)
            }
        }
        "deleteExercise" -> {
            val item = day?.exercises?.find { it.exerciseId == editingExerciseId }
            if (item != null) RoutineDeleteDialog("Remove exercise from this day?", busy, close) {
                model.deleteRoutineExercise(item.id, close)
            }
        }
        "start" -> if (day != null) {
            RoutineStartDialog(day, date, busy, close) { mode ->
                model.startRoutineDay(day.id, date, mode) { first ->
                    close()
                    onOpenExercise(first)
                }
            }
        }
    }
}

@Composable
private fun RoutineLink(name: String, detail: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RoutineOrderRow(
    name: String,
    index: Int,
    size: Int,
    busy: Boolean,
    onMove: (Int) -> Unit,
    content: @Composable () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { content() }
        IconButton(
            onClick = { onMove(-1) },
            enabled = !busy && index > 0,
            modifier = Modifier.semantics { contentDescription = "Move $name up" }
        ) { Text("↑") }
        IconButton(
            onClick = { onMove(1) },
            enabled = !busy && index < size - 1,
            modifier = Modifier.semantics { contentDescription = "Move $name down" }
        ) { Text("↓") }
    }
}

@Composable
private fun RoutineNameDialog(title: String, original: String, busy: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(original) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, enabled = !busy) },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = !busy && name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } }
    )
}

@Composable
private fun RoutineDeleteDialog(title: String, busy: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = { Text("Previously logged workouts will remain in your history.") },
        confirmButton = { TextButton(onClick = onDelete, enabled = !busy) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } }
    )
}

@Composable
private fun RoutineStartDialog(
    day: RoutineDay, date: LocalDate, busy: Boolean, onDismiss: () -> Unit, onStart: (RoutineStartMode) -> Unit
) {
    var mode by rememberSaveable { mutableStateOf(RoutineStartMode.TARGETS) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Start ${day.name}") },
        text = {
            Column {
                Text("Workout date: $date")
                RoutineStartMode.entries.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = mode == option, enabled = !busy, role = Role.RadioButton,
                            onClick = { mode = option }
                        ).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = mode == option, onClick = null, enabled = !busy)
                        Text(option.title, Modifier.padding(start = 12.dp))
                    }
                }
                if (mode != RoutineStartMode.MANUAL) {
                    Text("Planned sets will be added to this day. Tap a planned set to enter your result.")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onStart(mode) }, enabled = !busy) { Text("Start") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } }
    )
}

@Composable
private fun RoutineTargetDialog(
    exercise: Exercise,
    existing: RoutineExercise?,
    units: UnitSystem,
    busy: Boolean,
    onDismiss: () -> Unit,
    onRemove: (() -> Unit)?,
    onSave: (RoutineExercise) -> Unit
) {
    val target = existing?.target
    var count by rememberSaveable { mutableStateOf((existing?.setCount ?: 3).toString()) }
    var weight by rememberSaveable { mutableStateOf(target?.weightKg?.let { editableNumber(units.displayWeight(it)) }.orEmpty()) }
    var reps by rememberSaveable { mutableStateOf(target?.reps?.toString().orEmpty()) }
    var distance by rememberSaveable { mutableStateOf(target?.distanceKm?.let { editableNumber(units.displayDistance(it)) }.orEmpty()) }
    var seconds by rememberSaveable { mutableStateOf(target?.seconds?.toString().orEmpty()) }
    val countValue = count.trim().toIntOrNull()
    val weightValue = weight.trim().replace(',', '.').toDoubleOrNull()?.let(units::storedWeight)
    val repsValue = reps.trim().toIntOrNull()
    val distanceValue = distance.trim().replace(',', '.').toDoubleOrNull()?.let(units::storedDistance)
    val secondsValue = seconds.trim().toIntOrNull()
    val valid = countValue != null && countValue in 1..100 &&
        (weight.isBlank() || weightValue != null && weightValue.isFinite() && weightValue >= 0) &&
        (distance.isBlank() || distanceValue != null && distanceValue.isFinite() && distanceValue >= 0) &&
        (reps.isBlank() || repsValue != null && repsValue >= 0) &&
        (seconds.isBlank() || secondsValue != null && secondsValue >= 0)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(exercise.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TargetInput("Sets (1–100)", count, busy, false) { count = it }
                exercise.type.fields.forEach { field ->
                    val label = units.fieldLabel(field)
                    when (field) {
                        LogField.WEIGHT -> TargetInput(label, weight, busy, true) { weight = it }
                        LogField.REPS -> TargetInput(label, reps, busy, false) { reps = it }
                        LogField.DISTANCE -> TargetInput(label, distance, busy, true) { distance = it }
                        LogField.TIME -> TargetInput(label, seconds, busy, false) { seconds = it }
                    }
                }
                Text("Targets apply to each set. Blank targets can use values from your prior workout.")
                if (onRemove != null) TextButton(onClick = onRemove, enabled = !busy) { Text("Remove exercise") }
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !busy, onClick = {
                val setCount = countValue ?: return@TextButton
                onSave(RoutineExercise(existing?.id ?: UUID.randomUUID().toString(), exercise.id, setCount,
                    RoutineTarget(weightValue, repsValue, distanceValue, secondsValue)))
            }) { Text("Save targets") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } }
    )
}

@Composable
private fun TargetInput(label: String, value: String, busy: Boolean, decimal: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, enabled = !busy,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number)
    )
}
