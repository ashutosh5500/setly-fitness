package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.R
import com.setly.fitness.domain.GoalDirection
import com.setly.fitness.domain.MeasurementEntry
import com.setly.fitness.domain.MeasurementGoal
import com.setly.fitness.domain.MeasurementType
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.storedWeight
import com.setly.fitness.domain.settings.weightUnit
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

@Composable
internal fun BodyTracker(
    model: WorkoutViewModel, date: LocalDate, settings: AppSettings, busy: Boolean,
    onHiddenMeasurementsChange: (Set<String>) -> Unit
) {
    val units = settings.unitSystem
    val types by model.measurementTypes.collectAsStateWithLifecycle()
    var typeId by rememberSaveable { mutableStateOf(MeasurementType.BODY_WEIGHT_ID) }
    var typeMenu by remember { mutableStateOf(false) }
    var addType by rememberSaveable { mutableStateOf(false) }
    var manageTypes by rememberSaveable { mutableStateOf(false) }
    var deleteType by rememberSaveable { mutableStateOf(false) }
    var editUnit by rememberSaveable { mutableStateOf(false) }
    var renameType by rememberSaveable { mutableStateOf(false) }
    var addEntry by rememberSaveable { mutableStateOf(false) }
    var editEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingGoal by rememberSaveable(typeId) { mutableStateOf(false) }
    var chart by rememberSaveable { mutableStateOf(false) }
    val trackedTypes = types.filter { it.isBodyWeight || it.id !in settings.hiddenMeasurementIds }
    LaunchedEffect(typeId, settings.hiddenMeasurementIds) {
        if (typeId != MeasurementType.BODY_WEIGHT_ID && typeId in settings.hiddenMeasurementIds) {
            typeId = MeasurementType.BODY_WEIGHT_ID
        }
    }
    val type = trackedTypes.find { it.id == typeId }
    val source = remember(model, typeId) { model.measurements(typeId) }
    val entries by key(typeId) { source.collectAsStateWithLifecycle(initialValue = emptyList()) }
    val goalFlow = remember(model, typeId) { model.measurementGoal(typeId) }
    val goal by key(typeId) { goalFlow.collectAsStateWithLifecycle(initialValue = null) }
    val unit = if (type?.isBodyWeight == true) units.weightUnit else type?.unit.orEmpty()
    fun display(value: Double) = if (type?.isBodyWeight == true) units.displayWeight(value) else value

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp)
    ) {
        Text(stringResource(R.string.workout_body_tracker), Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { typeMenu = true }, enabled = trackedTypes.isNotEmpty()) {
                    Text(type?.name ?: "Choose measurement")
                }
                DropdownMenu(typeMenu, onDismissRequest = { typeMenu = false }) {
                    trackedTypes.forEach { option ->
                        DropdownMenuItem(text = { Text(option.name) }, onClick = {
                            typeId = option.id
                            typeMenu = false
                        })
                    }
                }
            }
            TextButton(onClick = { manageTypes = true }, enabled = !busy) { Text("Manage measurements") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !chart, onClick = { chart = false }, label = { Text("History") })
            FilterChip(selected = chart, onClick = { chart = true }, label = { Text("Chart") })
            Spacer(Modifier.weight(1f))
            Button(onClick = { addEntry = true }, enabled = type != null && !busy) { Text("Add entry") }
        }
        if (type != null) {
            if (!type.isBodyWeight) {
                Row {
                    TextButton(onClick = { renameType = true }, enabled = !busy) { Text("Rename measurement") }
                    TextButton(onClick = { deleteType = true }, enabled = !busy) { Text("Delete measurement") }
                }
                TextButton(onClick = { editUnit = true }, enabled = !busy) { Text("Change unit") }
            }
            val currentGoal = goal
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (currentGoal != null) {
                        Text("Goal: ${currentGoal.direction.label.lowercase()} ${editableNumber(display(currentGoal.target))} $unit",
                            style = MaterialTheme.typography.titleSmall)
                        val latest = entries.firstOrNull { it.date <= LocalDate.now() }
                        val remaining = latest?.let { currentGoal.remaining(it.value) }
                        Text(when {
                            remaining == null -> "Log a measurement to see progress."
                            remaining == 0.0 -> "Goal reached"
                            else -> "${editableNumber(display(remaining))} $unit to go"
                        }, style = MaterialTheme.typography.bodySmall)
                    }
                }
                TextButton(onClick = { editingGoal = true }, enabled = !busy) {
                    Text(if (currentGoal == null) "Set goal" else "Edit goal")
                }
            }
        }
        if (entries.isEmpty()) {
            Text("No entries yet.", Modifier.padding(vertical = 16.dp))
        } else if (chart) {
            val points = entries.asReversed().map { it.date to display(it.value) }.filter { it.second.isFinite() }
            MeasurementChart(points, unit, goal?.let { display(it.target) }?.takeIf { it.isFinite() })
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                    Surface(
                        onClick = { editEntryId = entry.id },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        val value = "${editableNumber(display(entry.value))} $unit"
                        val entryDate = entry.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                        if (index == 0) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(R.string.body_latest_reading), style = MaterialTheme.typography.labelLarge)
                                Text(value, style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(listOf(entryDate, entry.time).filter { it.isNotBlank() }.joinToString(" · "))
                                if (entry.comment.isNotBlank()) Text(entry.comment, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(entryDate)
                                if (entry.time.isNotEmpty()) Text(entry.time, style = MaterialTheme.typography.bodySmall)
                                if (entry.comment.isNotBlank()) Text(entry.comment, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(value)
                        }
                    }
                }
            }
        }
    }

    if (manageTypes) {
        val savedTypes = types
        val available = MeasurementType.CommonMeasurements.filter { template ->
            savedTypes.none { it.id == template.id || it.name.equals(template.name, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { manageTypes = false },
            title = { Text("Manage measurements") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(savedTypes, key = { it.id }) { option ->
                        val checked = option.isBodyWeight || option.id !in settings.hiddenMeasurementIds
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                enabled = !busy && !option.isBodyWeight,
                                onCheckedChange = { enabled ->
                                    val hidden = settings.hiddenMeasurementIds
                                    onHiddenMeasurementsChange(if (enabled) hidden - option.id else hidden + option.id)
                                },
                                modifier = Modifier.semantics { contentDescription = "Track ${option.name}" }
                            )
                            Text(option.name)
                        }
                    }
                    if (available.isNotEmpty()) {
                        item { Text("Measurement catalogue", style = MaterialTheme.typography.titleSmall) }
                    }
                    items(available, key = { "available:${it.id}" }) { template ->
                        TextButton(enabled = !busy, onClick = {
                            model.addMeasurementType(template) {
                                typeId = template.id
                                manageTypes = false
                            }
                        }) { Text("Add ${template.name} (${template.unit})") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { manageTypes = false }) { Text("Done") } },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { manageTypes = false; addType = true }) {
                    Text("New measurement")
                }
            }
        )
    }

    if (type != null && editingGoal) {
        val savedGoal = goal
        val initial = savedGoal?.let { editableNumber(display(it.target)) }.orEmpty()
        MeasurementGoalDialog(
            initial = initial,
            initialDirection = savedGoal?.direction ?: GoalDirection.AT_MOST,
            unit = unit,
            busy = busy,
            onDismiss = { editingGoal = false },
            onRemove = savedGoal?.let { { model.deleteMeasurementGoal(typeId) { editingGoal = false } } },
            onSave = { value, direction ->
                val target = if (savedGoal != null && value == initial.toDoubleOrNull()) savedGoal.target
                    else if (type.isBodyWeight) units.storedWeight(value) else value
                model.saveMeasurementGoal(MeasurementGoal(typeId, target, direction)) { editingGoal = false }
            }
        )
    }

    if (editUnit && type != null && !type.isBodyWeight) {
        MeasurementUnitDialog(type, busy, onDismiss = { editUnit = false }) { updated, factor ->
            model.changeMeasurementUnit(type, updated, factor) { editUnit = false }
        }
    }

    if (deleteType && type != null && !type.isBodyWeight) {
        AlertDialog(
            onDismissRequest = { if (!busy) deleteType = false },
            title = { Text("Delete ${type.name}?") },
            text = { Text("This removes the measurement, all its readings, and its goal.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    model.removeMeasurementType(type.id) {
                        deleteType = false
                        typeId = MeasurementType.BODY_WEIGHT_ID
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { deleteType = false }) { Text("Cancel") }
            }
        )
    }

    if (addType || renameType) {
        var name by rememberSaveable { mutableStateOf(if (renameType) type?.name.orEmpty() else "") }
        var customUnit by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                if (!busy) {
                    addType = false
                    renameType = false
                }
            },
            title = { Text(if (renameType) "Rename measurement" else "New measurement") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, enabled = !busy)
                    if (!renameType) OutlinedTextField(customUnit, { customUnit = it }, label = { Text("Unit, e.g. cm") }, singleLine = true, enabled = !busy)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && name.isNotBlank() && (renameType || customUnit.isNotBlank()), onClick = {
                    if (renameType) {
                        model.renameMeasurementType(typeId, name) { renameType = false }
                        return@TextButton
                    }
                    val id = UUID.randomUUID().toString()
                    model.addMeasurementType(MeasurementType(id, name, customUnit)) {
                        typeId = id
                        addType = false
                    }
                }) { Text(if (renameType) "Save" else "Create") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { addType = false; renameType = false }) { Text("Cancel") } }
        )
    }

    val existing = entries.find { it.id == editEntryId }
    if (type != null && (addEntry || existing != null)) {
        val initial = existing?.let { editableNumber(display(it.value)) }.orEmpty()
        MeasurementEntryDialog(
            title = type.name,
            unit = unit,
            date = existing?.date ?: date,
            initial = initial,
            initialComment = existing?.comment.orEmpty(),
            time = existing?.time.orEmpty(),
            editing = existing != null,
            busy = busy,
            onDismiss = { addEntry = false; editEntryId = null },
            onDelete = existing?.let { { deleteEntryId = it.id; editEntryId = null } },
            onSave = { day, recordedTime, value, comment ->
                val stored = if (existing != null && value == initial.toDoubleOrNull()) existing.value
                    else if (type.isBodyWeight) units.storedWeight(value) else value
                val updated = existing?.copy(value = stored, comment = comment)
                    ?: MeasurementEntry(
                        type.id, day, stored,
                        id = if (recordedTime.isEmpty()) "local:${type.id}:$day"
                            else "local:${type.id}:$day:$recordedTime",
                        time = recordedTime,
                        comment = comment
                    )
                model.saveMeasurement(updated, existing != null) {
                    addEntry = false
                    editEntryId = null
                }
            }
        )
    }
    entries.find { it.id == deleteEntryId }?.let { entry ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleteEntryId = null },
            title = { Text("Delete entry?") },
            text = { Text("Remove this measurement recorded on ${entry.date}?") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    model.deleteMeasurement(entry.id) { deleteEntryId = null }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleteEntryId = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun MeasurementUnitDialog(
    type: MeasurementType, busy: Boolean, onDismiss: () -> Unit, onSave: (String, Double?) -> Unit
) {
    var unit by rememberSaveable(type.id) { mutableStateOf(type.unit) }
    var convert by rememberSaveable(type.id) { mutableStateOf(true) }
    var input by rememberSaveable(type.id) { mutableStateOf("") }
    val factor = input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Change measurement unit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(unit, { unit = it }, label = { Text("New unit") }, singleLine = true, enabled = !busy)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = convert, onCheckedChange = { convert = it }, enabled = !busy,
                        modifier = Modifier.semantics { contentDescription = "Convert readings and goal" }
                    )
                    Text("Convert readings and goal")
                }
                if (convert) {
                    OutlinedTextField(
                        value = input, onValueChange = { input = it },
                        label = { Text("Conversion factor") },
                        supportingText = { Text("Enter how many new units equal 1 ${type.unit}.") },
                        singleLine = true, enabled = !busy, isError = input.isNotBlank() && factor == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                } else {
                    Text("Only the unit label changes. Saved numbers stay the same.")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && unit.isNotBlank() && unit.trim() != type.unit && (!convert || factor != null),
                onClick = { onSave(unit.trim(), factor.takeIf { convert }) }
            ) { Text("Save unit") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MeasurementEntryDialog(
    title: String, unit: String, date: LocalDate, initial: String, initialComment: String, time: String,
    editing: Boolean, busy: Boolean, onDismiss: () -> Unit, onDelete: (() -> Unit)?,
    onSave: (LocalDate, String, Double, String) -> Unit
) {
    var dateInput by rememberSaveable { mutableStateOf(date.toString()) }
    var timeInput by rememberSaveable { mutableStateOf(time) }
    var input by rememberSaveable { mutableStateOf(initial) }
    var comment by rememberSaveable { mutableStateOf(initialComment) }
    val parsedDate = remember(dateInput) { runCatching { LocalDate.parse(dateInput.trim()) }.getOrNull() }
    val parsedTime = remember(timeInput, editing) {
        val trimmed = timeInput.trim()
        if (editing || trimmed.isEmpty()) trimmed
        else if (Regex("[0-9]{2}:[0-9]{2}").matches(trimmed)) {
            runCatching { LocalTime.parse(trimmed).toString() }.getOrNull()
        } else null
    }
    val value = input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (editing) "Edit $title" else "Log $title") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (editing) Text(listOf(date.toString(), time).filter { it.isNotEmpty() }.joinToString(" · "))
                else OutlinedTextField(dateInput, { dateInput = it }, label = { Text("Date (YYYY-MM-DD)") },
                    isError = parsedDate == null, singleLine = true, enabled = !busy)
                if (!editing) OutlinedTextField(
                    timeInput, { timeInput = it }, label = { Text("Time (HH:mm, optional)") },
                    isError = parsedTime == null, singleLine = true, enabled = !busy
                )
                OutlinedTextField(input, { input = it }, label = { Text("Value ($unit)") },
                    isError = input.isNotBlank() && value == null, singleLine = true, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(comment, { comment = it }, label = { Text("Comment") },
                    enabled = !busy, maxLines = 3)
                if (onDelete != null) TextButton(onClick = onDelete, enabled = !busy) { Text("Delete entry") }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && parsedDate != null && parsedTime != null && value != null, onClick = {
                if (parsedDate != null && parsedTime != null && value != null) onSave(parsedDate, parsedTime, value, comment)
            }) { Text("Save entry") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MeasurementChart(points: List<Pair<LocalDate, Double>>, unit: String, target: Double?) {
    if (points.isEmpty()) return
    val min = points.minOf { it.second }
    val max = points.maxOf { it.second }
    val chartMin = minOf(min, target ?: min)
    val chartMax = maxOf(max, target ?: max)
    val first = points.first().first
    val last = points.last().first
    val span = (last.toEpochDay() - first.toEpochDay()).coerceAtLeast(1L)
    val accent = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val goalColor = MaterialTheme.colorScheme.tertiary
    val low = editableNumber(min)
    val high = editableNumber(max)
    Text("Latest: ${editableNumber(points.last().second)} $unit", Modifier.padding(top = 12.dp))
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(208.dp)
            .padding(8.dp)
            .semantics {
                contentDescription =
                    "Measurement chart with ${points.size} entries, from $low to $high $unit"
            }) {
        val margin = 5.dp.toPx()
        val width = size.width - 2 * margin
        val height = size.height - 2 * margin
        for (line in 0..2) {
            val y = margin + height * line / 2
            drawLine(grid, Offset(margin, y), Offset(size.width - margin, y))
        }
        fun positionY(value: Double): Float {
            val fraction = if (chartMax == chartMin) 0.5f else ((value - chartMin) / (chartMax - chartMin)).toFloat()
            return margin + height * (1f - fraction)
        }
        if (target != null) {
            val y = positionY(target)
            drawLine(goalColor, Offset(margin, y), Offset(size.width - margin, y),
                strokeWidth = 2.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())))
        }
        var previous: Offset? = null
        for ((day, value) in points) {
            val xFraction = if (points.size == 1) 0.5f else ((day.toEpochDay() - first.toEpochDay()).toDouble() / span).toFloat()
            val point = Offset(margin + width * xFraction, positionY(value))
            previous?.let { drawLine(accent, it, point, strokeWidth = 2.dp.toPx()) }
            drawCircle(accent, 3.dp.toPx(), point)
            previous = point
        }
    }
    Text("$first  to  $last", style = MaterialTheme.typography.bodySmall)
    Text("Range: $low–$high $unit", style = MaterialTheme.typography.bodySmall)
    if (target != null) Text("Goal line: ${editableNumber(target)} $unit", color = goalColor, style = MaterialTheme.typography.bodySmall)
}
