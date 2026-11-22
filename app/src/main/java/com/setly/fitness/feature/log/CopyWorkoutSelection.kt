package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.UnitSystem
import java.time.LocalDate

@Composable
internal fun CopyWorkoutSelection(
    source: LocalDate,
    destination: LocalDate,
    sets: List<WorkoutSet>?,
    exercises: List<Exercise>,
    units: UnitSystem,
    busy: Boolean,
    onDismiss: () -> Unit,
    moving: Boolean = false,
    onTransfer: (Set<String>) -> Unit
) {
    var excluded by rememberSaveable(source.toString()) { mutableStateOf(arrayListOf<String>()) }
    val excludedIds = excluded.toHashSet()
    val selectedIds = sets.orEmpty().map { it.id }.toSet() - excludedIds
    val byExercise = exercises.associateBy { it.id }
    val groups = sets.orEmpty().groupBy { it.exerciseId }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (moving) "Move workout sets" else "Copy workout sets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (moving) "Selected sets will move from $source to $destination. Existing sets on $destination will be kept."
                    else "Choose sets from $source to add to $destination. Existing sets on $destination will be kept.")
                when {
                    sets == null -> CircularProgressIndicator()
                    sets.isEmpty() -> Text("No sets on this day.")
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                        groups.forEach { (exerciseId, group) ->
                            val exercise = byExercise[exerciseId]
                            val ids = group.map { it.id }.toSet()
                            item(key = "exercise-$exerciseId") {
                                val state = when {
                                    ids.all { it in selectedIds } -> ToggleableState.On
                                    ids.none { it in selectedIds } -> ToggleableState.Off
                                    else -> ToggleableState.Indeterminate
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TriStateCheckbox(
                                        state = state,
                                        enabled = !busy,
                                        onClick = {
                                            excluded = ArrayList(if (state == ToggleableState.On) excludedIds + ids else excludedIds - ids)
                                        }
                                    )
                                    Text(exercise?.name ?: "Exercise", style = MaterialTheme.typography.titleSmall)
                                }
                            }
                            items(group, key = { it.id }) { set ->
                                val checked = set.id in selectedIds
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 16.dp)
                                        .toggleable(checked, enabled = !busy, role = Role.Checkbox) { enabled ->
                                            excluded = ArrayList(if (enabled) excludedIds - set.id else excludedIds + set.id)
                                        }
                                        .heightIn(min = 48.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked, onCheckedChange = null, enabled = !busy)
                                    Text(setDescription(exercise, set, units), Modifier.padding(start = 12.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onTransfer(selectedIds) }, enabled = selectedIds.isNotEmpty() && !busy) {
                Text(if (moving) "Move selected sets" else "Copy selected sets")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Choose another day") } }
    )
}
