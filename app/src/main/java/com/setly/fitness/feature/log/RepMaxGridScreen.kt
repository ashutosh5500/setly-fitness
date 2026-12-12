package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.MAX_GRID_REPS
import com.setly.fitness.domain.RepMaxFavourite
import com.setly.fitness.domain.RepMaxRecord
import com.setly.fitness.domain.repMaxCells
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.weightUnit
import java.util.UUID

private val cellHeight = 56.dp

@Composable
internal fun RepMaxGridScreen(model: WorkoutViewModel, exercises: List<Exercise>, units: UnitSystem) {
    val records by remember(model) { model.repMaxRecords() }.collectAsStateWithLifecycle(initialValue = null)
    val favourites by remember(model) { model.repMaxFavourites() }.collectAsStateWithLifecycle(initialValue = null)
    val busy by model.busy.collectAsStateWithLifecycle()
    val result = records
    val grouped = remember(result) { result.orEmpty().groupBy { it.exerciseId } }
    val candidates = remember(exercises, grouped) {
        exercises.filter { it.id in grouped }.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
    }
    var exerciseIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var repFilter by rememberSaveable { mutableStateOf("") }
    var filterDialog by rememberSaveable { mutableStateOf<String?>(null) }
    var appliedDefault by rememberSaveable { mutableStateOf(false) }
    fun applyFavourite(favourite: RepMaxFavourite) {
        exerciseIds = favourite.exerciseIds.takeIf { it.isNotEmpty() }?.let { ArrayList(it) }
        repFilter = favourite.repCounts.joinToString(", ")
    }
    LaunchedEffect(favourites) {
        val loaded = favourites
        if (!appliedDefault && loaded != null) {
            appliedDefault = true
            loaded.firstOrNull { it.isDefault }?.let(::applyFavourite)
        }
    }
    var detail by remember { mutableStateOf<Pair<Int, RepMaxRecord>?>(null) }
    val shown = remember(candidates, exerciseIds) {
        val included = exerciseIds?.toSet()
        candidates.filter { included == null || it.id in included }
    }
    val maxReps = result?.maxOfOrNull { it.reps } ?: 0
    val reps = remember(repFilter, maxReps) { parseRepFilter(repFilter).orEmpty().ifEmpty { (1..maxReps).toList() } }
    val cells = remember(shown, grouped, reps) {
        shown.associate { it.id to repMaxCells(grouped[it.id].orEmpty(), reps) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = appliedDefault && candidates.isNotEmpty(), onClick = { filterDialog = "exercise" }) { Text("Exercises") }
            OutlinedButton(enabled = appliedDefault && result?.isNotEmpty() == true, onClick = { filterDialog = "reps" }) { Text("Rep counts") }
        }
        TextButton(enabled = favourites != null, onClick = { filterDialog = "favourites" }) { Text("Favourites") }
        if (result == null || !appliedDefault) CircularProgressIndicator()
        else if (result.isEmpty()) Text("Log a completed weight-and-reps set to see your rep maxes.")
        else if (shown.isEmpty()) Text("No exercises match your selection.")
        else {
            Row(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(Modifier.width(144.dp)) {
                    RepMaxLabel("Exercise", header = true)
                    for (exercise in shown) RepMaxLabel(exercise.name)
                }
                VerticalDivider(Modifier.height(cellHeight * (shown.size + 1)))
                LazyRow {
                    itemsIndexed(reps, key = { _, count -> count }) { columnIndex, count ->
                        Column(Modifier.width(92.dp)) {
                            RepMaxLabel(if (count == 1) "1 rep" else "$count reps", header = true)
                            for (exercise in shown) {
                                val record = cells[exercise.id]?.get(columnIndex)
                                if (record == null) RepMaxLabel("—")
                                else TextButton(
                                    onClick = { detail = count to record }, modifier = Modifier
                                        .fillMaxWidth()
                                        .height(cellHeight)
                                ) {
                                    Text(editableNumber(units.displayWeight(record.weightKg)), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            Text("Weights in ${units.weightUnit}. Tap a weight to see the recorded set.",
                modifier = Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall)
        }
    }

    if (filterDialog == "exercise") RepMaxExerciseDialog(candidates, exerciseIds, onDismiss = { filterDialog = null }) {
        exerciseIds = it
        filterDialog = null
    }
    if (filterDialog == "reps") {
        var input by rememberSaveable { mutableStateOf(repFilter) }
        val parsed = parseRepFilter(input)
        AlertDialog(
            onDismissRequest = { filterDialog = null },
            title = { Text("Rep counts") },
            text = {
                OutlinedTextField(input, { input = it }, label = { Text("Counts separated by commas") },
                    placeholder = { Text("1, 3, 5, 8") }, isError = parsed == null,
                    supportingText = { Text("Enter 1–$MAX_GRID_REPS, or leave blank to show all counts.") })
            },
            confirmButton = { TextButton(enabled = parsed != null, onClick = {
                repFilter = parsed.orEmpty().joinToString(", ")
                filterDialog = null
            }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { filterDialog = null }) { Text("Cancel") } }
        )
    }
    if (filterDialog == "favourites") RepMaxFavouritesDialog(
        favourites = favourites.orEmpty(), busy = busy, canSave = shown.isNotEmpty(),
        onDismiss = { filterDialog = null },
        onChoose = { applyFavourite(it); filterDialog = null },
        onSaveCurrent = { filterDialog = "saveFavourite" },
        onDefault = model::setDefaultRepMaxFavourite,
        onDelete = model::deleteRepMaxFavourite
    )
    if (filterDialog == "saveFavourite") {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!busy) filterDialog = "favourites" },
            title = { Text("Save rep-max favourite") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Favourite name") }, singleLine = true, enabled = !busy) },
            confirmButton = {
                TextButton(enabled = !busy && name.isNotBlank() && shown.isNotEmpty(), onClick = {
                    model.saveRepMaxFavourite(RepMaxFavourite(UUID.randomUUID().toString(), name.trim(),
                        exerciseIds.orEmpty(), parseRepFilter(repFilter).orEmpty())) {
                        filterDialog = "favourites"
                    }
                }) { Text("Save favourite") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { filterDialog = "favourites" }) { Text("Cancel") } }
        )
    }
    detail?.let { (column, record) ->
        val name = candidates.find { it.id == record.exerciseId }?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${editableNumber(units.displayWeight(record.weightKg))} ${units.weightUnit} · ${record.reps} reps")
                    Text("Logged on ${record.date}")
                    if (column != record.reps) Text("This ${record.reps}-rep set fills the $column-rep cell.")
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun RepMaxLabel(text: String, header: Boolean = false) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(cellHeight),
        color = if (header) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface
    ) {
        Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
            Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun RepMaxExerciseDialog(
    candidates: List<Exercise>, selected: List<String>?, onDismiss: () -> Unit, onApply: (ArrayList<String>?) -> Unit
) {
    var checked by rememberSaveable {
        mutableStateOf<List<String>>(ArrayList(selected ?: candidates.map { it.id }))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exercises") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row {
                    TextButton(onClick = { checked = ArrayList(candidates.map { it.id }) }) { Text("Select all") }
                    TextButton(onClick = { checked = arrayListOf() }) { Text("Clear") }
                }
                for (exercise in candidates) {
                    val selected = exercise.id in checked
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(selected, role = Role.Checkbox) {
                                checked =
                                    ArrayList(if (it) checked + exercise.id else checked - exercise.id)
                            }
                            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(selected, onCheckedChange = null)
                        Text(exercise.name, Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            onApply(checked.takeUnless { it.size == candidates.size }?.let(::ArrayList))
        }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RepMaxFavouritesDialog(
    favourites: List<RepMaxFavourite>, busy: Boolean, canSave: Boolean, onDismiss: () -> Unit,
    onChoose: (RepMaxFavourite) -> Unit, onSaveCurrent: () -> Unit, onDefault: (String?) -> Unit,
    onDelete: (String) -> Unit
) {
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val deleting = favourites.find { it.id == deletingId }
    if (deleting != null) {
        AlertDialog(onDismissRequest = { if (!busy) deletingId = null },
            title = { Text("Delete ${deleting.name}?") },
            confirmButton = { TextButton(enabled = !busy, onClick = { onDelete(deleting.id); deletingId = null }) { Text("Delete") } },
            dismissButton = { TextButton(enabled = !busy, onClick = { deletingId = null }) { Text("Cancel") } })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rep-max favourites") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (favourites.isEmpty()) Text("No saved filters yet.")
                for (favourite in favourites) {
                    TextButton(enabled = !busy, onClick = { onChoose(favourite) }) { Text(favourite.name) }
                    val exercises = if (favourite.exerciseIds.isEmpty()) "All exercises" else "${favourite.exerciseIds.size} exercises"
                    val counts = if (favourite.repCounts.isEmpty()) "All rep counts" else favourite.repCounts.joinToString(", ")
                    Text("$exercises · $counts", style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(enabled = !busy, onClick = { onDefault(if (favourite.isDefault) null else favourite.id) }) {
                            Text(if (favourite.isDefault) "Clear default" else "Set as default")
                        }
                        TextButton(enabled = !busy, onClick = { deletingId = favourite.id }) { Text("Delete") }
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && canSave, onClick = onSaveCurrent) { Text("Save current filters") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

private fun parseRepFilter(input: String): List<Int>? {
    if (input.isBlank()) return emptyList()
    val counts = input.split(',').map { value ->
        value.trim().toIntOrNull()?.takeIf { it in 1..MAX_GRID_REPS } ?: return null
    }
    return counts.distinct().sorted()
}
