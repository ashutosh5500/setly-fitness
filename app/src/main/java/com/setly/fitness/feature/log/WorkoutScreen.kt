package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag as androidxTestTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.setly.fitness.domain.*
import com.setly.fitness.ui.theme.ReferenceAccent
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(model: WorkoutViewModel) {
    val exercises by model.exercises.collectAsStateWithLifecycle()
    val observedSets by model.sets.collectAsStateWithLifecycle()
    val observedHistory by model.history.collectAsStateWithLifecycle()
    val dateText by model.date.collectAsStateWithLifecycle()
    val selectedId by model.selectedId.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val date = LocalDate.parse(dateText)
    val sets = observedSets.filter { it.date == date }
    val history = observedHistory.filter { it.exerciseId == selectedId }
    val selected = exercises.find { it.id == selectedId }
    var route by rememberSaveable { mutableStateOf("home") }
    var returnRoute by rememberSaveable { mutableStateOf("home") }
    var category by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var create by rememberSaveable { mutableStateOf(false) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var copy by rememberSaveable { mutableStateOf(false) }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val back = {
        when {
            route == "track" -> route = returnRoute
            route == "list" && category.isNotEmpty() -> category = ""
            else -> route = "home"
        }
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        isBackEnabled = route != "home", onBackCompleted = back
    )
    val openLibrary = { category = ""; search = ""; route = "list" }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            ReferenceToolbar(
                title = when (route) { "list" -> if (category.isEmpty()) "All Exercises" else category; "track" -> selected?.name ?: "Exercise"; else -> "Setly" },
                canGoBack = route != "home", onBack = back,
                onCalendar = if (route != "list") ({ calendar = true }) else null,
                onAdd = if (route == "list") ({ create = true }) else openLibrary
            )
            when (route) {
                "home" -> {
                    var drag by remember { mutableFloatStateOf(0f) }
                    Column(Modifier.fillMaxSize().pointerInput(dateText) {
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = {
                                if (kotlin.math.abs(drag) > 80.dp.toPx()) model.moveDate(if (drag < 0) 1 else -1)
                            },
                            onHorizontalDrag = { change, amount -> change.consume(); drag += amount }
                        )
                    }) {
                        DateNavigation(date, { model.moveDate(-1) }, { model.moveDate(1) }, { calendar = true })
                        if (sets.isEmpty()) {
                            Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text("Workout Log Empty", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                EmptyAction("+", "Start New Workout", openLibrary)
                                EmptyAction("▤", "Copy Previous Workout") { copy = true }
                            }
                        } else {
                            LazyColumn(Modifier.weight(1f)) {
                                sets.groupBy { it.exerciseId }.forEach { (id, group) ->
                                    val exercise = exercises.find { it.id == id }
                                    item(key = "header-$id") {
                                        Row(Modifier.fillMaxWidth().clickable {
                                            model.select(id); returnRoute = "home"; route = "track"
                                        }.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column {
                                                Text(exercise?.name ?: "Exercise", fontSize = 18.sp)
                                                Text(exercise?.category.orEmpty(), fontSize = 12.sp, color = ReferenceAccent)
                                            }
                                            Text("›", fontSize = 28.sp, color = ReferenceAccent)
                                        }
                                    }
                                    items(group, key = { it.id }) { set ->
                                        SetRow(exercise, set, busy,
                                            onComplete = { exercise?.let { model.save(it, set.copy(completed = !set.completed)) {} } },
                                            onSelect = { model.select(id); returnRoute = "home"; route = "track" })
                                    }
                                }
                            }
                            TextButton(onClick = openLibrary, modifier = Modifier.fillMaxWidth()) { Text("+  Add Exercise") }
                            TextButton(onClick = { copy = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Copy Previous Workout") }
                        }
                    }
                }
                "list" -> {
                    OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth().padding(10.dp),
                        singleLine = true, placeholder = { Text("Search exercises") })
                    LazyColumn {
                        if (category.isEmpty() && search.isBlank()) {
                            items(exercises.map { it.category }.distinct().sorted(), key = { it }) { name ->
                                ReferenceListRow(name) { category = name }
                            }
                        } else {
                            items(exercises.filter {
                                (category.isEmpty() || it.category == category) &&
                                    (it.name.contains(search, true) || it.category.contains(search, true))
                            }, key = { it.id }) { exercise ->
                                ReferenceListRow(exercise.name) {
                                    model.select(exercise.id); returnRoute = "list"; route = "track"
                                }
                            }
                        }
                    }
                }
                "track" -> if (selected != null) {
                    ExerciseTracking(selected, date, sets.filter { it.exerciseId == selected.id }, history, busy,
                        onSave = { set, done -> model.save(selected, set, done) },
                        onComplete = { model.save(selected, it.copy(completed = !it.completed)) {} },
                        onDelete = { deletingId = it.id })
                }
            }
        }
    }
    if (create) ExerciseDialog(onDismiss = { create = false }, onSave = {
        model.addExercise(it) { create = false; returnRoute = "list"; route = "track" }
    })
    if (calendar) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(onDismissRequest = { calendar = false }, confirmButton = {
            TextButton(onClick = {
                picker.selectedDateMillis?.let { model.setDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                calendar = false
            }) { Text("OK") }
        }, dismissButton = { TextButton(onClick = { calendar = false }) { Text("Cancel") } }) {
            DatePicker(picker)
            TextButton(onClick = { model.today(); calendar = false }) { Text("Today") }
        }
    }
    if (copy) AlertDialog(onDismissRequest = { copy = false }, title = { Text("Copy Previous Workout") },
        text = { Text("Copy the most recent workout before $date to this date? Copied sets will be incomplete.") },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            model.copyPreviousWorkout { count -> copy = false; notice = if (count == 0) "No previous workout found" else "$count sets copied" }
        }) { Text("Copy") } },
        dismissButton = { TextButton(onClick = { copy = false }) { Text("Cancel") } })
    deletingId?.let { id ->
        AlertDialog(onDismissRequest = { deletingId = null }, title = { Text("Delete Set") },
            text = { Text("Are you sure you want to delete the selected set?") },
            confirmButton = { TextButton(enabled = !busy, onClick = { model.delete(id); deletingId = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deletingId = null }) { Text("Cancel") } })
    }
    (error ?: notice)?.let { message ->
        AlertDialog(onDismissRequest = { model.clearError(); notice = null },
            title = { Text(if (error != null) "Unable to save" else "Workout") }, text = { Text(message) },
            confirmButton = { TextButton(onClick = { model.clearError(); notice = null }) { Text("OK") } })
    }
}

@Composable
private fun ReferenceToolbar(title: String, canGoBack: Boolean, onBack: () -> Unit,
    onCalendar: (() -> Unit)?, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp).background(Color(0xFF303030)),
        verticalAlignment = Alignment.CenterVertically) {
        if (canGoBack) ToolbarAction("‹", "Navigate up", onBack)
        else Box(Modifier.padding(8.dp).size(30.dp).background(ReferenceAccent), contentAlignment = Alignment.Center) {
            Text("S", color = Color.White, fontSize = 22.sp)
        }
        Text(title, color = Color.White, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        onCalendar?.let { action ->
            IconButton(onClick = action, modifier = Modifier.semantics { contentDescription = "Calendar" }) {
                Canvas(Modifier.size(24.dp)) {
                    val stroke = 2.dp.toPx()
                    drawRect(Color.White, topLeft = androidx.compose.ui.geometry.Offset(stroke, stroke * 2),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke * 2, size.height - stroke * 3),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    drawLine(Color.White, androidx.compose.ui.geometry.Offset(stroke, size.height * .4f),
                        androidx.compose.ui.geometry.Offset(size.width - stroke, size.height * .4f), stroke)
                }
            }
        }
        ToolbarAction("+", "Add exercise", onAdd)
    }
}

@Composable
private fun ToolbarAction(symbol: String, description: String, action: () -> Unit) {
    TextButton(onClick = action, modifier = Modifier.size(48.dp).semantics { contentDescription = description },
        contentPadding = PaddingValues(0.dp)) { Text(symbol, color = Color.White, fontSize = 32.sp) }
}

@Composable
private fun DateNavigation(date: LocalDate, previous: () -> Unit, next: () -> Unit, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(44.dp).background(Color(0xFF171717)), verticalAlignment = Alignment.CenterVertically) {
        TextButton(previous, modifier = Modifier.width(56.dp).semantics { contentDescription = "Previous Day" }) {
            Text("‹", color = ReferenceAccent, fontSize = 32.sp)
        }
        Text(if (date == LocalDate.now()) "TODAY" else date.toString(), color = Color.White,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).clickable(onClick = choose).padding(12.dp))
        TextButton(next, modifier = Modifier.width(56.dp).semantics { contentDescription = "Next Day" }) {
            Text("›", color = ReferenceAccent, fontSize = 32.sp)
        }
    }
    HorizontalDivider(thickness = 3.dp, color = ReferenceAccent)
}

@Composable
private fun EmptyAction(symbol: String, label: String, action: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = action).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(symbol, color = ReferenceAccent, fontSize = 36.sp)
        Text(label, fontSize = 16.sp)
    }
}

@Composable
private fun ReferenceListRow(name: String, onClick: () -> Unit) {
    Text(name, fontSize = 18.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp))
    HorizontalDivider()
}

@Composable
private fun SetRow(exercise: Exercise?, set: WorkoutSet, busy: Boolean, onComplete: () -> Unit, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(setDescription(exercise, set), modifier = Modifier.weight(1f), fontSize = 18.sp)
        Checkbox(checked = set.completed, enabled = !busy, onCheckedChange = { onComplete() },
            modifier = Modifier.semantics { contentDescription = "Complete set: ${setDescription(exercise, set)}" })
    }
    if (set.note.isNotBlank()) Text(set.note, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp))
    HorizontalDivider()
}

@Composable
private fun ExerciseTracking(exercise: Exercise, date: LocalDate, sets: List<WorkoutSet>, history: List<WorkoutSet>,
    busy: Boolean, onSave: (WorkoutSet, () -> Unit) -> Unit, onComplete: (WorkoutSet) -> Unit, onDelete: (WorkoutSet) -> Unit) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    var editId by rememberSaveable(exercise.id, date.toString()) { mutableStateOf<String?>(null) }
    var weight by rememberSaveable(exercise.id, date.toString()) { mutableStateOf("") }
    var reps by rememberSaveable(exercise.id, date.toString()) { mutableStateOf("") }
    var distance by rememberSaveable(exercise.id, date.toString()) { mutableStateOf("") }
    var seconds by rememberSaveable(exercise.id, date.toString()) { mutableStateOf("") }
    var note by rememberSaveable(exercise.id, date.toString()) { mutableStateOf("") }
    var validation by rememberSaveable { mutableStateOf(false) }
    val original = sets.find { it.id == editId }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(44.dp).background(Color(0xFF171717))) {
            listOf("TRACK", "HISTORY", "GRAPH").forEachIndexed { index, label ->
                Column(Modifier.weight(1f).fillMaxHeight().clickable { scope.launch { pager.animateScrollToPage(index) } }) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    HorizontalDivider(thickness = 3.dp, color = if (pager.currentPage == index) ReferenceAccent else Color.Transparent)
                }
            }
        }
        HorizontalPager(pager, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    item {
                        Column(Modifier.padding(top = 10.dp)) {
                            exercise.type.fields.forEach { field ->
                                val value = when (field) { LogField.WEIGHT -> weight; LogField.REPS -> reps; LogField.DISTANCE -> distance; LogField.TIME -> seconds }
                                TrackingField(field, value) { input ->
                                    when (field) { LogField.WEIGHT -> weight = input; LogField.REPS -> reps = input; LogField.DISTANCE -> distance = input; LogField.TIME -> seconds = input }
                                    validation = false
                                }
                            }
                            OutlinedTextField(note, { note = it }, label = { Text("Set note") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            if (validation) Text("Please enter a valid value for each field", color = MaterialTheme.colorScheme.error)
                            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(onClick = {
                                    val candidate = WorkoutSet(original?.id ?: java.util.UUID.randomUUID().toString(), exercise.id, date,
                                        weight.replace(',', '.').toDoubleOrNull(), reps.toIntOrNull(), distance.replace(',', '.').toDoubleOrNull(),
                                        seconds.toIntOrNull(), note, original?.completed ?: true, original?.createdAt ?: System.currentTimeMillis())
                                    if (!validateSet(exercise, candidate)) validation = true
                                    else onSave(candidate) { editId = null }
                                }, enabled = !busy && (editId == null || original != null), shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF149E88), contentColor = Color.White), modifier = Modifier.weight(1f)) {
                                    Text(if (editId == null) "SAVE" else "UPDATE")
                                }
                                Button(onClick = { editId = null; weight = ""; reps = ""; distance = ""; seconds = ""; note = ""; validation = false },
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2980B9), contentColor = Color.White), modifier = Modifier.weight(1f)) { Text("CLEAR") }
                            }
                        }
                    }
                    items(sets, key = { it.id }) { set ->
                        Column(Modifier.background(if (editId == set.id) ReferenceAccent.copy(alpha = .15f) else Color.Transparent)) {
                            SetRow(exercise, set, busy, { onComplete(set) }, {
                                editId = set.id; weight = set.weightKg?.toString().orEmpty(); reps = set.reps?.toString().orEmpty()
                                distance = set.distanceKm?.toString().orEmpty(); seconds = set.durationSeconds?.toString().orEmpty(); note = set.note
                            })
                            if (editId == set.id) TextButton(onClick = { onDelete(set); editId = null }) { Text("Delete Set") }
                        }
                    }
                }
                1 -> LazyColumn(Modifier.fillMaxSize().androidxTestTag("exercise-history")) {
                    if (history.isEmpty()) item { Text("You have not saved any workouts for this exercise", Modifier.padding(20.dp)) }
                    history.asReversed().groupBy { it.date }.forEach { (day, daySets) ->
                        item(key = "date-$day") { Text(day.toString(), color = ReferenceAccent, modifier = Modifier.padding(12.dp)) }
                        items(daySets, key = { it.id }) { set ->
                            Text(setDescription(exercise, set), fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                        }
                    }
                }
                2 -> Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) { HistoryChart(exercise, history) }
            }
        }
    }
}

@Composable
private fun TrackingField(field: LogField, value: String, onChange: (String) -> Unit) {
    val integer = field == LogField.REPS || field == LogField.TIME
    val step = when (field) { LogField.WEIGHT -> 2.5; LogField.DISTANCE -> 0.1; else -> 1.0 }
    Column(Modifier.padding(bottom = 10.dp)) {
        Text(field.label.uppercase(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        HorizontalDivider(color = ReferenceAccent, thickness = 2.dp)
        Row(Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                val n = ((value.replace(',', '.').toDoubleOrNull() ?: 0.0) - step).coerceAtLeast(0.0)
                onChange(if (integer) n.toInt().toString() else n.toString())
            }) { Text("−", fontSize = 32.sp) }
            BasicTextField(value, onChange, modifier = Modifier.widthIn(min = 100.dp, max = 160.dp)
                .semantics { contentDescription = field.label },
                textStyle = TextStyle(fontSize = 26.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(ReferenceAccent), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal))
            TextButton(onClick = {
                val n = (value.replace(',', '.').toDoubleOrNull() ?: 0.0) + step
                onChange(if (integer) n.toInt().toString() else n.toString())
            }) { Text("+", fontSize = 32.sp) }
        }
    }
}
