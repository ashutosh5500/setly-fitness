package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.RoutineDay
import com.setly.fitness.domain.RoutineExercise
import com.setly.fitness.domain.RoutineGroup
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.RoutineTarget
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayDistance
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.fieldLabel
import com.setly.fitness.domain.settings.storedDistance
import com.setly.fitness.domain.settings.storedWeight
import com.setly.fitness.ui.theme.ScreenEdgePadding
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

/**
 * Routines, three levels deep: the list of routines, one routine's workout days, and one day's
 * exercises with their targets. Each level has a title (with its rare actions in a ⋮ menu),
 * a list, and one primary button pinned at the bottom.
 */
@Composable
internal fun RoutineScreen(
    model: WorkoutViewModel,
    date: LocalDate,
    exercises: List<Exercise>,
    units: UnitSystem,
    busy: Boolean,
    routineId: String?,
    dayId: String?,
    weekStart: DayOfWeek = DayOfWeek.MONDAY,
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
    val context = androidx.compose.ui.platform.LocalContext.current

    var startDayId by rememberSaveable(routineId) { mutableStateOf<String?>(null) }
    // Start a day straight away with its planned targets. Only ask first when the log is showing
    // a date other than today, so sets never land on an unexpected day.
    fun start(target: RoutineDay) {
        if (date != LocalDate.now()) { startDayId = target.id; dialog = "start"; return }
        model.startRoutineDay(target.id, date, defaultStartMode(target)) { first -> onOpenExercise(first) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = ScreenEdgePadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (routineId == null) {
            RoutineHeading(stringResource(R.string.workout_routines))
            Text(stringResource(R.string.routine_purpose), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 8.dp)) {
                if (routines.isEmpty()) routineEmpty(R.string.routine_empty_title, R.string.routine_empty)
                itemsIndexed(routines, key = { _, item -> item.id }) { _, item ->
                    RoutineLink(item.name,
                        if (item.days.isEmpty()) stringResource(R.string.routine_no_days)
                        else item.days.joinToString(" · ") { it.name },
                        onClick = { onRoutine(item.id) })
                }
            }
            RoutinePrimaryAction(stringResource(R.string.routine_new), Icons.Filled.Add, !busy) { dialog = "newRoutine" }
        } else if (routine != null && dayId == null) {
            RoutineHeading(routine.name, menuDescription = stringResource(R.string.routine_options), busy = busy, actions = listOf(
                R.string.routine_edit_notes to { dialog = "notes" },
                R.string.routine_rename to { dialog = "renameRoutine" },
                R.string.routine_duplicate to { dialog = "duplicate" },
                R.string.routine_delete to { dialog = "deleteRoutine" }
            ))
            if (routine.notes.isNotBlank()) Text(routine.notes, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (routine.days.isEmpty()) routineEmpty(R.string.routine_days_empty_title, R.string.routine_add_day_help)
                itemsIndexed(routine.days, key = { _, item -> item.id }) { _, item ->
                    RoutineDayCard(
                        name = item.name,
                        exercises = item.exercises.map { byId[it.exerciseId]?.name ?: stringResource(R.string.workout_exercise_fallback) },
                        busy = busy,
                        onOpen = { onDay(item.id) },
                        onStart = if (item.exercises.isNotEmpty()) ({ start(item) }) else null
                    )
                }
            }
            OutlinedButton(onClick = { dialog = "newDay" }, enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp), shape = MaterialTheme.shapes.large
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.routine_add_day), style = MaterialTheme.typography.titleMedium)
            }
        } else if (day != null) {
            val groupsByExercise = day.groups.flatMap { group -> group.exerciseIds.map { it to group } }.toMap()
            val canGroup = day.exercises.map { it.exerciseId }.distinct().count { it !in groupsByExercise } >= 2
            val position = routine.days.indexOfFirst { it.id == day.id }
            RoutineHeading(day.name, menuDescription = stringResource(R.string.routine_day_options), busy = busy, actions = listOfNotNull(
                R.string.routine_rename to { dialog = "renameDay" },
                if (position > 0) R.string.routine_move_day_up to { model.moveRoutineDay(routine.id, day.id, -1) } else null,
                if (position in 0 until routine.days.size - 1) R.string.routine_move_day_down to { model.moveRoutineDay(routine.id, day.id, 1) } else null,
                if (canGroup) R.string.routine_group_exercises to { groupEditor = "" } else null,
                if (day.exercises.isNotEmpty()) R.string.routine_other_start to { startDayId = day.id; dialog = "start" } else null,
                R.string.routine_delete_day to { dialog = "deleteDay" }
            ))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { dialog = "chooseExercise" }, enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.routine_add_exercise))
                }
                TextButton(onClick = { dialog = "addFromWorkout" }, enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.routine_add_from_workout))
                }
            }
            addedMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (day.exercises.isEmpty()) routineEmpty(R.string.routine_exercises_empty_title, R.string.routine_exercises_empty)
                for (group in day.groups) {
                    item(key = "routine-group-${group.id}") {
                        val description = stringResource(R.string.routine_edit_group, group.name)
                        TextButton(onClick = { groupEditor = group.id }, enabled = !busy,
                            modifier = Modifier.heightIn(min = 48.dp)) {
                            GroupColourMarker(group.colourArgb)
                            Text(group.name, Modifier.padding(end = 8.dp))
                            Icon(Icons.Filled.Edit, contentDescription = description, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                itemsIndexed(day.exercises, key = { _, item -> item.id }) { index, item ->
                    val exercise = byId[item.exerciseId]
                    val name = exercise?.name ?: stringResource(R.string.workout_exercise_fallback)
                    val startMode = item.startMode
                    val detail = when {
                        exercise?.archived == true -> stringResource(R.string.routine_exercise_hidden)
                        startMode == RoutineStartMode.MANUAL || startMode == RoutineStartMode.PREVIOUS -> startMode.title
                        else -> targetSummary(item, exercise, units)
                    }
                    RoutineOrderRow(name, index, day.exercises.size, busy, { model.moveRoutineExercise(day.id, item.id, it) }) {
                        RoutineLink(
                            name,
                            listOfNotNull(groupsByExercise[item.exerciseId]?.name, detail).joinToString(" · "),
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
            RoutinePrimaryAction(stringResource(R.string.routine_start_day, day.name), Icons.Filled.PlayArrow,
                !busy && day.exercises.isNotEmpty()) { start(day) }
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
            RoutineNameDialog(stringResource(if (editing) R.string.routine_rename_title else R.string.routine_new_title),
                if (editing) routine?.name.orEmpty() else "", busy, close) { name ->
                val id = if (editing) routine?.id else UUID.randomUUID().toString()
                if (id != null) model.saveRoutine(id, name) { close(); onRoutine(id) }
            }
        }
        "duplicate" -> if (routine != null) {
            RoutineNameDialog(stringResource(R.string.routine_duplicate_title),
                stringResource(R.string.routine_copy_name, routine.name), busy, close) { name ->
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
                titleOverride = stringResource(R.string.routine_choose_workout),
                onSelect = { source ->
                    close()
                    model.addRoutineExercisesFromWorkout(day.id, source) { count ->
                        addedMessage = if (count == 0) context.getString(R.string.routine_added_none)
                            else context.resources.getQuantityString(R.plurals.routine_added_from_workout, count, count)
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
                    title = { Text(stringResource(R.string.routine_move_title)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            if (choices.isEmpty()) Text(stringResource(R.string.routine_move_none))
                            if (choices.isNotEmpty() && day.groups.any { entry.exerciseId in it.exerciseIds }) {
                                Text(stringResource(R.string.routine_move_leaves_group),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            for (choice in choices) {
                                TextButton(
                                    enabled = !busy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    onClick = { model.moveExerciseToRoutineDay(entry.id, choice.id, close) }
                                ) { Text(choice.name, Modifier.weight(1f)) }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = close, enabled = !busy) { Text(stringResource(R.string.routine_cancel)) } }
                )
            }
        }
        "newDay", "renameDay" -> if (routine != null) {
            val editing = dialog == "renameDay"
            RoutineNameDialog(stringResource(if (editing) R.string.routine_rename_day_title else R.string.routine_new_day_title),
                if (editing) day?.name.orEmpty() else "", busy, close) { name ->
                val id = if (editing) day?.id else UUID.randomUUID().toString()
                if (id != null) model.saveRoutineDay(routine.id, id, name) { close(); onDay(id) }
            }
        }
        "deleteRoutine" -> if (routine != null) {
            RoutineDeleteDialog(stringResource(R.string.routine_delete_title, routine.name),
                stringResource(R.string.routine_delete_confirm), busy, close) {
                model.deleteRoutine(routine.id) { close(); onRoutine(null) }
            }
        }
        "deleteDay" -> if (day != null) {
            RoutineDeleteDialog(stringResource(R.string.routine_delete_title, day.name),
                stringResource(R.string.routine_delete_confirm), busy, close) {
                model.deleteRoutineDay(day.id) { close(); onDay(null) }
            }
        }
        "chooseExercise" -> if (day != null) {
            var search by rememberSaveable { mutableStateOf("") }
            val used = day.exercises.map { it.exerciseId }.toSet()
            AlertDialog(
                onDismissRequest = close,
                title = { Text(stringResource(R.string.routine_add_exercise)) },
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
                dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.routine_cancel)) } }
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
            if (item != null) RoutineDeleteDialog(stringResource(R.string.routine_remove_exercise_title),
                stringResource(R.string.routine_remove_confirm), busy, close) {
                model.deleteRoutineExercise(item.id, close)
            }
        }
        "start" -> routine?.days?.find { it.id == startDayId }?.let { startDay ->
            RoutineStartDialog(startDay, date, busy, close) { mode ->
                model.startRoutineDay(startDay.id, date, mode) { first ->
                    close()
                    onOpenExercise(first)
                }
            }
        }
    }
}

/** Screen title, with this level's rare actions behind one ⋮ menu beside it. */
@Composable
private fun RoutineHeading(
    title: String,
    menuDescription: String? = null,
    busy: Boolean = false,
    actions: List<Pair<Int, () -> Unit>> = emptyList()
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (actions.isNotEmpty() && menuDescription != null) Box {
            IconButton(onClick = { menu = true }, enabled = !busy) {
                Icon(Icons.Filled.MoreVert, contentDescription = menuDescription)
            }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                actions.forEach { (label, action) ->
                    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { menu = false; action() })
                }
            }
        }
    }
}

private fun LazyListScope.routineEmpty(title: Int, hint: Int) = item(key = "routine-empty") {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(stringResource(hint), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RoutinePrimaryAction(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick, Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp), enabled = enabled,
        shape = MaterialTheme.shapes.large) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun RoutineLink(name: String, detail: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            Modifier
                .heightIn(min = 64.dp)
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(detail, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A list row with up/down arrows beside it to change its position. */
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
        if (size > 1) Column {
            IconButton(onClick = { onMove(-1) }, enabled = !busy && index > 0) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.routine_move_up, name))
            }
            IconButton(onClick = { onMove(1) }, enabled = !busy && index < size - 1) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.routine_move_down, name))
            }
        }
    }
}

@Composable
private fun RoutineNameDialog(title: String, original: String, busy: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(original) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.routine_name)) },
                singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = !busy && name.isNotBlank()) { Text(stringResource(R.string.routine_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.routine_cancel)) } }
    )
}

@Composable
private fun RoutineNotesDialog(notes: String, busy: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(notes) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.routine_notes_title)) },
        text = {
            OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.routine_notes)) }, enabled = !busy,
                minLines = 3, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(onClick = { onSave(text) }, enabled = !busy) { Text(stringResource(R.string.routine_save)) } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.routine_cancel)) } }
    )
}

@Composable
private fun RoutineDeleteDialog(title: String, confirm: String, busy: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = { Text(stringResource(R.string.routine_delete_message)) },
        confirmButton = {
            TextButton(onClick = onDelete, enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.routine_cancel)) } }
    )
}

@Composable
private fun RoutineStartDialog(
    day: RoutineDay, date: LocalDate, busy: Boolean, onDismiss: () -> Unit, onStart: (RoutineStartMode) -> Unit
) {
    val hasInstructions = day.exercises.any { it.startMode != null }
    var mode by rememberSaveable { mutableStateOf(if (hasInstructions) RoutineStartMode.TEMPLATE else RoutineStartMode.TARGETS) }
    val dateText = remember(date) {
        if (date == LocalDate.now()) null else date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.routine_start_title, day.name)) },
        text = {
            Column {
                dateText?.let {
                    Text(stringResource(R.string.routine_start_date, it), style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                }
                RoutineStartMode.entries.filter { hasInstructions || it != RoutineStartMode.TEMPLATE }.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = mode == option,
                                enabled = !busy,
                                role = androidx.compose.ui.semantics.Role.RadioButton,
                                onClick = { mode = option }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = mode == option, onClick = null, enabled = !busy)
                        Text(option.title, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (mode != RoutineStartMode.MANUAL) {
                    Text(stringResource(R.string.routine_start_hint), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(mode) }, enabled = !busy) { Text(stringResource(R.string.routine_start_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.routine_cancel)) } }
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
                TargetInput(stringResource(R.string.routine_target_sets), count, busy, false) { count = it }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = bySet,
                            enabled = !busy,
                            role = androidx.compose.ui.semantics.Role.Checkbox,
                            onValueChange = { bySet = it }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = bySet, onCheckedChange = null, enabled = !busy)
                    Text(stringResource(R.string.routine_target_per_set), Modifier.padding(start = 12.dp))
                }
                if (bySet) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedSet = index - 1 }, enabled = !busy && index > 0) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.routine_target_previous_set))
                        }
                        Text(stringResource(R.string.routine_target_set_of, index + 1, setCount ?: 1),
                            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        IconButton(onClick = { selectedSet = index + 1 }, enabled = !busy && index + 1 < (setCount ?: 1)) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.routine_target_next_set))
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
                Text(stringResource(R.string.routine_target_start_label), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Box {
                    OutlinedButton(onClick = { modeMenu = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(mode?.title ?: stringResource(R.string.routine_target_start_default), Modifier.weight(1f))
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.routine_target_start_default)) },
                            onClick = { mode = null; modeMenu = false })
                        RoutineStartMode.entries.filter { it != RoutineStartMode.TEMPLATE }.forEach { option ->
                            DropdownMenuItem(text = { Text(option.title) }, onClick = { mode = option; modeMenu = false })
                        }
                    }
                }
                if (onMove != null || onRemove != null) HorizontalDivider(Modifier.padding(top = 8.dp))
                if (onMove != null) TextButton(onClick = onMove, enabled = !busy) {
                    Text(stringResource(R.string.routine_target_move))
                }
                if (onRemove != null) TextButton(onClick = onRemove, enabled = !busy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text(stringResource(R.string.routine_target_remove))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !busy, onClick = {
                val size = setCount ?: return@TextButton
                onSave(RoutineExercise(
                    existing?.id ?: UUID.randomUUID().toString(), exercise.id, size,
                    uniformTarget ?: RoutineTarget(), targets.filterNotNull(), mode
                ))
            }) { Text(stringResource(R.string.routine_target_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.routine_cancel)) } }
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
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number)
    )
}

/** The start choice used by the Start button: routine instructions when any exercise has them, otherwise planned targets. */
private fun defaultStartMode(day: RoutineDay): RoutineStartMode =
    if (day.exercises.any { it.startMode != null }) RoutineStartMode.TEMPLATE else RoutineStartMode.TARGETS

/** "3 sets · 60 kg × 8", or "3 sets" when no target is set, so the plan reads like a log entry. */
@Composable
private fun targetSummary(item: RoutineExercise, exercise: Exercise?, units: UnitSystem): String {
    val sets = pluralStringResource(R.plurals.routine_planned_sets, item.setCount, item.setCount)
    return when {
        item.setTargets.isNotEmpty() -> stringResource(R.string.routine_target_varies, sets)
        item.target == RoutineTarget() -> sets
        else -> "$sets · " + setDescription(exercise, WorkoutSet("", item.exerciseId, LocalDate.MIN,
            weightKg = item.target.weightKg, reps = item.target.reps,
            distanceKm = item.target.distanceKm, durationSeconds = item.target.seconds), units)
    }
}

/** One day of a routine: its name, the exercises in it, and a Start button so it can be used without opening it. */
@Composable
private fun RoutineDayCard(name: String, exercises: List<String>, busy: Boolean, onOpen: () -> Unit, onStart: (() -> Unit)?) {
    Surface(onClick = onOpen, enabled = !busy, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.routine_edit_day, name),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                if (exercises.isEmpty()) stringResource(R.string.routine_day_no_exercises) else exercises.joinToString("\n"),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onStart != null) FilledTonalButton(onClick = onStart, enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.routine_start_day, name))
            }
        }
    }
}
