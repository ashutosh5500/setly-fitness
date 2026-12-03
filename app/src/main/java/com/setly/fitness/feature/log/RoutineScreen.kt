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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.setly.fitness.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.domain.*
import com.setly.fitness.domain.settings.*
import java.time.DayOfWeek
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
    weekStart: DayOfWeek = DayOfWeek.SUNDAY,
    onRoutine: (String?) -> Unit,
    onDay: (String?) -> Unit,
    onOpenExercise: (String) -> Unit
) {
    val routines by model.routines.collectAsStateWithLifecycle()
    val routine = routines.find { it.id == routineId }
    val day = routine?.days?.find { it.id == dayId }
    var addedMessage by rememberSaveable(dayId) { mutableStateOf<String?>(null) }
    val byId = remember(exercises) { exercises.associateBy { it.id } }
    var dialog by rememberSaveable(routineId, dayId) { mutableStateOf<String?>(null) }
    var editingExerciseId by rememberSaveable(dayId) { mutableStateOf<String?>(null) }
    var editingEntryId by rememberSaveable(dayId) { mutableStateOf<String?>(null) }
    var groupEditor by rememberSaveable(dayId) { mutableStateOf<String?>(null) }
    val close = { dialog = null }

    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (routineId == null) {
            RoutineHeading(stringResource(R.string.workout_routines))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    RoutineOverview(
                        label = stringResource(R.string.routine_training_plans),
                        headline = routines.size.toString(),
                        detail = if (routines.isEmpty()) stringResource(R.string.routine_empty)
                            else stringResource(R.string.routine_choose_saved)
                    )
                }
                itemsIndexed(routines, key = { _, item -> item.id }) { _, item ->
                    RoutineLink(item.name, "${item.days.size} workout days", onClick = { onRoutine(item.id) })
                }
            }
            RoutinePrimaryAction(stringResource(R.string.routine_new), !busy) { dialog = "newRoutine" }
        } else if (routine != null && dayId == null) {
            RoutineHeading(routine.name)
            if (routine.notes.isNotBlank()) Text(routine.notes, Modifier.padding(vertical = 4.dp),
                maxLines = 4, overflow = TextOverflow.Ellipsis)
            Row {
                TextButton(onClick = { dialog = "renameRoutine" }, enabled = !busy) { Text("Rename") }
                TextButton(onClick = { dialog = "deleteRoutine" }, enabled = !busy) { Text("Delete routine") }
            }
            Row {
                TextButton(onClick = { dialog = "notes" }, enabled = !busy) { Text("Edit notes") }
                TextButton(onClick = { dialog = "duplicate" }, enabled = !busy) { Text("Duplicate routine") }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (routine.days.isEmpty()) item {
                    Text(stringResource(R.string.routine_add_day_help), Modifier.padding(vertical = 12.dp))
                }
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
            RoutinePrimaryAction(stringResource(R.string.routine_add_day), !busy) { dialog = "newDay" }
        } else if (day != null) {
            RoutineHeading(day.name)
            Row {
                TextButton(onClick = { dialog = "renameDay" }, enabled = !busy) { Text("Rename") }
                TextButton(onClick = { dialog = "deleteDay" }, enabled = !busy) { Text("Delete day") }
            }
            OutlinedButton(onClick = { dialog = "chooseExercise" }, enabled = !busy) { Text("Add exercise") }
            TextButton(onClick = { dialog = "addFromWorkout" }, enabled = !busy) {
                Text("Add exercises from workout")
            }
            addedMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (day.exercises.isEmpty()) Text("Add exercises and set targets for this day.", Modifier.padding(vertical = 16.dp))
            val groupsByExercise = day.groups.flatMap { group -> group.exerciseIds.map { it to group } }.toMap()
            if (day.exercises.map { it.exerciseId }.distinct().count { it !in groupsByExercise } >= 2) {
                TextButton(onClick = { groupEditor = "" }, enabled = !busy) { Text("Group routine exercises") }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val first = day.exercises.firstOrNull()
                val firstExercise = first?.let { byId[it.exerciseId] }
                if (firstExercise != null) item {
                    RoutineOverview(
                        label = stringResource(R.string.routine_first_exercise),
                        headline = firstExercise.name,
                        detail = firstExercise.type.title
                    )
                }
                for (group in day.groups) {
                    item(key = "routine-group-${group.id}") {
                        TextButton(onClick = { groupEditor = group.id }, enabled = !busy) {
                            GroupColourMarker(group.colourArgb)
                            Text(group.name)
                        }
                    }
                }
                itemsIndexed(day.exercises, key = { _, item -> item.id }) { index, item ->
                    val exercise = byId[item.exerciseId]
                    val name = exercise?.name ?: "Exercise"
                    RoutineOrderRow(name, index, day.exercises.size, busy, { model.moveRoutineExercise(day.id, item.id, it) }) {
                        RoutineLink(
                            name,
                            listOfNotNull(groupsByExercise[item.exerciseId]?.name, when {
                                exercise?.archived == true -> "Hidden"
                                item.startMode == RoutineStartMode.MANUAL -> "Log as you go"
                                item.startMode == RoutineStartMode.PREVIOUS -> "Use previous workout values"
                                else -> "${item.setCount} planned sets"
                            }).joinToString(" · "),
                            enabled = !busy && exercise != null,
                            onClick = {
                                editingExerciseId = item.exerciseId
                                editingEntryId = item.id
                                dialog = "editExercise"
                            }
                        )
                    }
                }
            }
            RoutinePrimaryAction(stringResource(R.string.routine_start), !busy && day.exercises.isNotEmpty()) {
                dialog = "start"
            }
        }
    }

    val selectedGroupId = groupEditor
    if (selectedGroupId != null && day != null) {
        val group = day.groups.find { it.id == selectedGroupId }
        val unavailable = day.groups.filter { it.id != selectedGroupId }.flatMap { it.exerciseIds }.toSet()
        val allowed = day.exercises.map { it.exerciseId }.distinct().filterNot { it in unavailable }
        if (selectedGroupId.isEmpty() || group != null) WorkoutGroupDialog(
            day = date, current = group?.forWorkout(date), available = allowed.mapNotNull(byId::get), busy = busy,
            onDismiss = { groupEditor = null },
            onSave = {
                model.saveRoutineGroup(day.id, RoutineGroup(it.id, it.name, it.exerciseIds,
                    it.autoAdvance, it.startRestTimer, it.colourArgb)) { groupEditor = null }
            },
            onDelete = { model.deleteRoutineGroup(selectedGroupId) { groupEditor = null } }
        )
    }

    when (dialog) {
        "newRoutine", "renameRoutine" -> {
            val editing = dialog == "renameRoutine"
            RoutineNameDialog(if (editing) "Rename routine" else "New routine", if (editing) routine?.name.orEmpty() else "", busy, close) { name ->
                val id = if (editing) routine?.id else UUID.randomUUID().toString()
                if (id != null) model.saveRoutine(id, name) { close(); onRoutine(id) }
            }
        }
        "duplicate" -> if (routine != null) {
            RoutineNameDialog("Duplicate routine", "${routine.name} copy", busy, close) { name ->
                model.duplicateRoutine(routine.id, name) { id -> close(); onRoutine(id) }
            }
        }
        "notes" -> if (routine != null) {
            RoutineNotesDialog(routine.notes, busy, close) { notes ->
                model.updateRoutineNotes(routine.id, notes, close)
            }
        }
        "addFromWorkout" -> if (day != null) {
            WorkoutCalendar(
                date = date, exercises = exercises, datesFor = model::workoutCategories,
                onDismiss = close, choosingCopySource = true, weekStart = weekStart,
                titleOverride = "Choose a previous workout",
                onSelect = { source ->
                    close()
                    model.addRoutineExercisesFromWorkout(day.id, source) { count ->
                        addedMessage = when (count) {
                            0 -> "No new logged exercises to add."
                            1 -> "Added 1 exercise using previous workout values."
                            else -> "Added $count exercises using previous workout values."
                        }
                    }
                }
            )
        }
        "moveExercise" -> if (routine != null && day != null) {
            val entry = day.exercises.find { it.id == editingEntryId }
            if (entry != null) {
                val choices = routine.days.filter { candidate ->
                    candidate.id != day.id && candidate.exercises.none { it.exerciseId == entry.exerciseId }
                }
                AlertDialog(
                    onDismissRequest = { if (!busy) close() },
                    title = { Text("Move exercise to another day") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            if (choices.isEmpty()) Text("No other day can accept this exercise.")
                            if (choices.isNotEmpty() && day.groups.any { entry.exerciseId in it.exerciseIds }) {
                                Text("Moving the exercise removes it from its group on this day.")
                            }
                            for (choice in choices) {
                                TextButton(
                                    enabled = !busy,
                                    onClick = { model.moveExerciseToRoutineDay(entry.id, choice.id, close) }
                                ) { Text(choice.name) }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = close, enabled = !busy) { Text("Cancel") } }
                )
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
                            editingEntryId = null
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
            val item = day.exercises.find { it.id == editingEntryId }
            if (exercise != null) RoutineTargetDialog(
                exercise, item, units, busy, close,
                onRemove = item?.let { { dialog = "deleteExercise" } },
                onMove = if (item != null && routine.days.size > 1) ({ dialog = "moveExercise" }) else null
            ) { entry ->
                model.saveRoutineExercise(day.id, entry, close)
            }
        }
        "deleteExercise" -> {
            val item = day?.exercises?.find { it.id == editingEntryId }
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
private fun RoutineHeading(title: String) {
    Text(title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun RoutineOverview(label: String, headline: String, detail: String) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(headline, style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(detail, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun RoutinePrimaryAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled,
        shape = MaterialTheme.shapes.large) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text("→")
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
        Row(Modifier.heightIn(min = 56.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", color = MaterialTheme.colorScheme.primary)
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
private fun RoutineNotesDialog(notes: String, busy: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(notes) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Edit routine notes") },
        text = {
            OutlinedTextField(text, { text = it }, label = { Text("Notes") }, enabled = !busy,
                minLines = 3, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(onClick = { onSave(text) }, enabled = !busy) { Text("Save") } },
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
    val hasInstructions = day.exercises.any { it.startMode != null }
    var mode by rememberSaveable { mutableStateOf(if (hasInstructions) RoutineStartMode.TEMPLATE else RoutineStartMode.TARGETS) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Start ${day.name}") },
        text = {
            Column {
                Text("Workout date: $date")
                RoutineStartMode.entries.filter { hasInstructions || it != RoutineStartMode.TEMPLATE }.forEach { option ->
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
    onMove: (() -> Unit)?,
    onSave: (RoutineExercise) -> Unit
) {
    var count by rememberSaveable { mutableStateOf((existing?.setCount?.coerceAtLeast(1) ?: 3).toString()) }
    var uniform by rememberSaveable { mutableStateOf(ArrayList(targetInputs(existing?.target, units))) }
    var bySet by rememberSaveable { mutableStateOf(existing?.setTargets?.isNotEmpty() == true) }
    var setInputs by rememberSaveable {
        mutableStateOf(ArrayList(existing?.setTargets.orEmpty().flatMap { targetInputs(it, units) }))
    }
    var selectedSet by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableStateOf(existing?.startMode) }
    var modeMenu by remember { mutableStateOf(false) }
    val fieldsPerSet = LogField.entries.size
    val setCount = count.trim().toIntOrNull()?.takeIf { it in 1..100 }
    val index = selectedSet.coerceAtMost(((setCount ?: 1) - 1))
    val uniformTarget = parseRoutineTarget(uniform, units)
    fun inputsForSet(set: Int) = LogField.entries.map { field ->
        setInputs.getOrNull(set * fieldsPerSet + field.ordinal) ?: uniform[field.ordinal]
    }
    val targets = if (bySet && setCount != null) List(setCount) { parseRoutineTarget(inputsForSet(it), units) }
        else emptyList()
    val valid = setCount != null && (if (bySet) targets.none { it == null } else uniformTarget != null)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(exercise.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    TextButton(onClick = { modeMenu = true }, enabled = !busy) {
                        Text(mode?.title ?: "Use the workout's start choice")
                    }
                    DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                        DropdownMenuItem(text = { Text("Use the workout's start choice") }, onClick = { mode = null; modeMenu = false })
                        RoutineStartMode.entries.filter { it != RoutineStartMode.TEMPLATE }.forEach { option ->
                            DropdownMenuItem(text = { Text(option.title) }, onClick = { mode = option; modeMenu = false })
                        }
                    }
                }
                TargetInput("Sets (1–100)", count, busy, false) { count = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = bySet, onCheckedChange = { bySet = it }, enabled = !busy)
                    Text("Different targets per set")
                }
                if (bySet) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selectedSet = index - 1 }, enabled = !busy && index > 0) {
                            Text("Previous")
                        }
                        Text("Set ${index + 1} of ${setCount ?: 1}")
                        TextButton(onClick = { selectedSet = index + 1 }, enabled = !busy && index + 1 < (setCount ?: 1)) {
                            Text("Next")
                        }
                    }
                }
                val values = if (bySet) inputsForSet(index) else uniform
                for (field in exercise.type.fields) {
                    val decimal = field == LogField.WEIGHT || field == LogField.DISTANCE
                    TargetInput(units.fieldLabel(field), values[field.ordinal], busy, decimal) { updated ->
                        if (bySet) {
                            setInputs = ArrayList(setInputs).apply {
                                while (size < (index + 1) * fieldsPerSet) add(uniform[size % fieldsPerSet])
                                set(index * fieldsPerSet + field.ordinal, updated)
                            }
                        } else {
                            uniform = ArrayList(uniform).apply { set(field.ordinal, updated) }
                        }
                    }
                }
                if (onMove != null) TextButton(onClick = onMove, enabled = !busy) { Text("Move to another day") }
                if (onRemove != null) TextButton(onClick = onRemove, enabled = !busy) { Text("Remove exercise") }
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !busy, onClick = {
                val size = setCount ?: return@TextButton
                onSave(RoutineExercise(
                    existing?.id ?: UUID.randomUUID().toString(), exercise.id, size,
                    uniformTarget ?: RoutineTarget(), targets.filterNotNull(), mode
                ))
            }) { Text("Save targets") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } }
    )
}

private fun targetInputs(target: RoutineTarget?, units: UnitSystem): List<String> = listOf(
    target?.weightKg?.let { editableNumber(units.displayWeight(it)) }.orEmpty(),
    target?.reps?.toString().orEmpty(),
    target?.distanceKm?.let { editableNumber(units.displayDistance(it)) }.orEmpty(),
    target?.seconds?.toString().orEmpty()
)

private fun parseRoutineTarget(inputs: List<String>, units: UnitSystem): RoutineTarget? {
    val (weight, reps, distance, seconds) = inputs.map { it.trim().replace(',', '.') }
    val weightKg = if (weight.isEmpty()) null else weight.toDoubleOrNull()?.let(units::storedWeight) ?: return null
    val repValue = if (reps.isEmpty()) null else reps.toIntOrNull() ?: return null
    val distanceKm = if (distance.isEmpty()) null else distance.toDoubleOrNull()?.let(units::storedDistance) ?: return null
    val duration = if (seconds.isEmpty()) null else seconds.toIntOrNull() ?: return null
    if (listOfNotNull(weightKg, distanceKm).any { !it.isFinite() || it < 0 } ||
        listOfNotNull(repValue, duration).any { it < 0 }) return null
    return RoutineTarget(weightKg, repValue, distanceKm, duration)
}

@Composable
private fun TargetInput(label: String, value: String, busy: Boolean, decimal: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, enabled = !busy,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number)
    )
}
