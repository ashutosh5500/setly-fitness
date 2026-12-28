package com.setly.fitness.feature.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.UnitSystem
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkoutCalendar(
    date: LocalDate,
    exercises: List<Exercise>,
    datesFor: (category: String?, exerciseId: String?) -> Flow<Map<LocalDate, List<String>>>,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    choosingCopySource: Boolean = false,
    choosingDestination: Boolean = false,
    showGuide: Boolean = false,
    guideBusy: Boolean = false,
    weekStart: DayOfWeek = DayOfWeek.MONDAY,
    onDismissGuide: () -> Unit = {},
    titleOverride: String? = null,
    setsForDay: ((LocalDate) -> Flow<List<WorkoutSet>>)? = null,
    units: UnitSystem = UnitSystem.METRIC
) {
    var monthText by rememberSaveable(date) { mutableStateOf(YearMonth.from(date).toString()) }
    var selectedDateText by rememberSaveable(date) { mutableStateOf(date.toString()) }
    val selectedDate = LocalDate.parse(selectedDateText)
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    var jump by rememberSaveable { mutableStateOf(false) }
    val month = YearMonth.parse(monthText)
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    val categories = remember(exercises) { exercises.map { it.category }.distinct().sorted() }
    val candidates = remember(exercises, category) {
        exercises.filter { category == null || it.category == category }.sortedBy { it.name }
    }
    val selectedExercise = candidates.find { it.id == exerciseId }
    val dates = remember(category, exerciseId) { datesFor(category, exerciseId) }
    val logged by key(category, exerciseId) { dates.collectAsStateWithLifecycle(initialValue = emptyMap()) }
    val canOpen: (LocalDate) -> Boolean = { day ->
        when {
            choosingCopySource -> day != date && day in logged
            choosingDestination -> day != date
            else -> true
        }
    }
    if (jump) {
        val picker = rememberDatePickerState(
            initialDisplayedMonthMillis = month.atDay(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialDisplayMode = DisplayMode.Input
        )
        val target = picker.selectedDateMillis?.let {
            java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate()
        }
        DatePickerDialog(
            onDismissRequest = { jump = false },
            confirmButton = {
                TextButton(enabled = target != null && (choosingCopySource || canOpen(target)), onClick = {
                    target?.let {
                        if (choosingCopySource) {
                            monthText = YearMonth.from(it).toString()
                            jump = false
                        } else {
                            if (setsForDay == null) onSelect(it) else {
                                monthText = YearMonth.from(it).toString()
                                selectedDateText = it.toString()
                                jump = false
                            }
                        }
                    }
                }) { Text(if (choosingCopySource) "Show month" else "Open day") }
            },
            dismissButton = { TextButton(onClick = { jump = false }) { Text("Back") } }
        ) { DatePicker(picker) }
        return
    }

    val locale = LocalConfiguration.current.locales[0]
    val selectDay: (LocalDate) -> Unit = { day ->
        if (setsForDay == null) onSelect(day) else selectedDateText = day.toString()
    }
    val start = (month.atDay(1).dayOfWeek.value - weekStart.value + 7) % 7
    val weekCount = (start + month.lengthOfMonth() + 6) / 7
    val title = titleOverride ?: when {
        choosingCopySource -> "Choose workout to copy"
        choosingDestination -> "Choose destination"
        else -> "Workout calendar"
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (setsForDay == null) title else stringResource(R.string.app_name), Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall)
                    if (!choosingCopySource) {
                        val today = LocalDate.now()
                        TextButton(enabled = canOpen(today), onClick = { monthText = YearMonth.from(today).toString(); selectDay(today) }) { Text("Today") }
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (setsForDay != null) Text(stringResource(R.string.calendar_title),
                        Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold)
                    FirstVisitGuide(
                        visible = showGuide,
                        heading = "Find a past workout",
                        message = "Highlighted dates have matching sets. Use Filters to narrow by category or exercise. Switch to the list to browse logged days.",
                        busy = guideBusy,
                        onDismiss = onDismissGuide
                    )
                    FilterChip(
                        selected = filtersOpen || category != null || exerciseId != null,
                        onClick = { filtersOpen = !filtersOpen },
                        label = { Text(if (filtersOpen) "Hide filters" else "Filters") }
                    )
                    AnimatedVisibility(filtersOpen, enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(FEEDBACK_MS)),
                        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(FEEDBACK_MS))) {
                        Column {
                            CalendarFilter("Category", category ?: "All categories", categories.map { it to it }, "All categories") {
                                category = it
                                exerciseId = null
                            }
                            CalendarFilter("Exercise", selectedExercise?.name ?: "All exercises",
                                candidates.map { it.id to it.name }, "All exercises") {
                                exerciseId = it
                            }
                        }
                    }
                    TextButton(onClick = { listMode = !listMode }) {
                        Text(if (listMode) "Show month view" else "Show workout list")
                    }
                    if (listMode) {
                        val selectableDates = logged.keys.sortedDescending().filter(canOpen)
                        if (selectableDates.isEmpty()) {
                            Text("No workouts match the selected filters.", modifier = Modifier.padding(vertical = 12.dp))
                        } else {
                            val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
                            LazyColumn(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 244.dp)
                            ) {
                                items(selectableDates, key = { it.toEpochDay() }) { day ->
                                    TextButton(onClick = { onSelect(day) }, modifier = Modifier.fillMaxWidth()) {
                                        Text(day.format(formatter) + " · " + logged[day].orEmpty().joinToString())
                                    }
                                }
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { jump = true }, modifier = Modifier.weight(1f)) {
                                Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface)
                            }
                            MonthArrow("‹", "Previous month") {
                                val previous = month.minusMonths(1)
                                monthText = previous.toString()
                                if (setsForDay != null) selectDay(previous.atDay(1))
                            }
                            MonthArrow("›", "Next month") {
                                val next = month.plusMonths(1)
                                monthText = next.toString()
                                if (setsForDay != null) selectDay(next.atDay(1))
                            }
                        }
                        Row {
                            for (index in 0..6) {
                                val weekday = weekStart.plus(index.toLong())
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(28.dp), contentAlignment = Alignment.Center
                                ) {
                                    Text(weekday.getDisplayName(TextStyle.NARROW, locale))
                                }
                            }
                        }
                        Column(Modifier.contentEntrance(month, 180) { old, new -> new.compareTo(old) }) {
                        repeat(weekCount) { week ->
                            Row {
                                repeat(7) { column ->
                                    val day = week * 7 + column - start + 1
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (day in 1..month.lengthOfMonth()) {
                                            val dayDate = month.atDay(day)
                                            val dayCategories = logged[dayDate].orEmpty()
                                            val hasWorkout = dayCategories.isNotEmpty()
                                            val selected = dayDate == selectedDate
                                            val label = dayDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = androidx.compose.animation.animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, androidx.compose.animation.core.tween(FEEDBACK_MS), label = "Selected date").value,
                                                border = if (selected) androidx.compose.foundation.BorderStroke(
                                                    1.dp, MaterialTheme.colorScheme.primary
                                                ) else null,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .padding(horizontal = 2.dp)
                                                    .selectable(
                                                        selected,
                                                        enabled = canOpen(dayDate),
                                                        role = Role.Button,
                                                        onClick = { selectDay(dayDate) })
                                                    .semantics {
                                                        contentDescription =
                                                            if (hasWorkout) "$label, workout logged: ${dayCategories.joinToString()}" else label
                                                    }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text(day.toString(), color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                            else if (canOpen(dayDate)) MaterialTheme.colorScheme.onSurface
                                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
                                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            if (hasWorkout) Box(
                                                                Modifier
                                                                    .size(5.dp)
                                                                    .background(
                                                                        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                                                        CircleShape
                                                                    )
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        }
                        if (setsForDay != null) {
                            Column(Modifier.contentEntrance(selectedDate)) {
                            val entriesFlow = remember(selectedDate, setsForDay) { setsForDay(selectedDate) }
                            val entries by key(selectedDate) { entriesFlow.collectAsStateWithLifecycle(initialValue = emptyList()) }
                            val byId = remember(exercises) { exercises.associateBy { it.id } }
                            Text(selectedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)),
                                Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.titleLarge)
                            val matching = entries.filter { set ->
                                (category == null || byId[set.exerciseId]?.category == category) &&
                                    (exerciseId == null || set.exerciseId == exerciseId)
                            }
                            if (matching.isEmpty()) Text(stringResource(R.string.calendar_no_sessions))
                            matching.forEach { set ->
                                val exercise = byId[set.exerciseId]
                                Surface(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
                                    Column(Modifier.padding(12.dp)) {
                                        exercise?.let { Text(it.name, style = MaterialTheme.typography.titleMedium) }
                                        Text(setDescription(exercise, set, units))
                                    }
                                }
                            }
                            Button(onClick = { onSelect(selectedDate) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.calendar_open_day))
                            }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val calendarCategoryColors = listOf(
    Color(0xFF2867B2), Color(0xFFAD3267), Color(0xFF2B7954), Color(0xFFC25022),
    Color(0xFF6B4AB7), Color(0xFF946916), Color(0xFF167C8A), Color(0xFFB64242)
)

internal fun workoutCategoryColor(category: String): Color =
    calendarCategoryColors[Math.floorMod(category.hashCode(), calendarCategoryColors.size)]

@Composable
private fun MonthArrow(symbol: String, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Text(symbol, style = MaterialTheme.typography.headlineSmall)
    }
}


@Composable
private fun CalendarFilter(
    label: String,
    selection: String,
    options: List<Pair<String, String>>,
    allLabel: String,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $selection")
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 300.dp)) {
            DropdownMenuItem(text = { Text(allLabel) }, onClick = {
                expanded = false
                onSelect(null)
            })
            options.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    expanded = false
                    onSelect(id)
                })
            }
        }
    }
}
