package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.WorkoutCopyDetails
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.WorkoutTiming
import com.setly.fitness.domain.settings.AppSettings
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
    sourceTiming: WorkoutTiming?,
    destinationTiming: WorkoutTiming?,
    sourceComment: String?,
    groupedExercises: Set<String>,
    settings: AppSettings,
    onCopyPreferencesChanged: (AppSettings) -> Unit,
    onTransfer: (Set<String>, Boolean, WorkoutCopyDetails) -> Unit
) {
    var excluded by rememberSaveable(source.toString()) { mutableStateOf(arrayListOf<String>()) }
    var includeTime by rememberSaveable(source.toString(), destination.toString(), moving) {
        mutableStateOf(moving || settings.copyWorkoutTime)
    }
    var includeComment by rememberSaveable(source.toString(), destination.toString(), moving) {
        mutableStateOf(moving || settings.copyWorkoutComment)
    }
    val hasComment = !sourceComment.isNullOrBlank()
    val hasRecordedTime = sourceTiming?.end != null
    val destinationRunning = destinationTiming != null && destinationTiming.end == null
    val canTransferTime = hasRecordedTime && !destinationRunning
    val excludedIds = excluded.toHashSet()
    val selectedIds = sets.orEmpty().map { it.id }.toSet() - excludedIds
    val selected = sets.orEmpty().filter { it.id in selectedIds }
    val canCopyNotes = !moving && selected.any { it.note.isNotBlank() }
    val canCopyGroups = !moving && selected.any { it.exerciseId in groupedExercises }
    val byExercise = exercises.associateBy { it.id }
    val groups = sets.orEmpty().groupBy { it.exerciseId }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (moving) "Move workout sets" else "Copy workout sets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (moving) "Selected sets will move from $source to $destination. Existing sets on $destination will be kept."
                    else "Choose sets from $source to add to $destination. Existing sets on $destination will be kept.")
                if (hasRecordedTime) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = canTransferTime && includeTime,
                                enabled = canTransferTime && !busy,
                                role = Role.Checkbox
                            ) { checked ->
                                includeTime = checked
                                if (!moving) onCopyPreferencesChanged(settings.copy(copyWorkoutTime = checked))
                            }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(canTransferTime && includeTime, onCheckedChange = null, enabled = canTransferTime && !busy)
                        Text(if (moving) "Move recorded workout time" else "Copy recorded workout time")
                    }
                    if (destinationRunning) {
                        Text("Stop the destination workout timer before transferring a recorded time.")
                    } else if (includeTime && destinationTiming != null) {
                        Text("This will replace the recorded workout time on $destination.")
                    }
                }
                if (hasComment) TransferOption(
                    if (moving) "Move workout comment" else "Copy workout comment", includeComment, !busy
                ) {
                    includeComment = it
                    if (!moving) onCopyPreferencesChanged(settings.copy(copyWorkoutComment = it))
                }
                if (canCopyNotes) TransferOption("Copy set notes", settings.copySetNotes, !busy) {
                    onCopyPreferencesChanged(settings.copy(copySetNotes = it))
                }
                if (canCopyGroups) TransferOption("Copy exercise groups", settings.copyWorkoutGroups, !busy) {
                    onCopyPreferencesChanged(settings.copy(copyWorkoutGroups = it))
                }
                when {
                    sets == null -> CircularProgressIndicator()
                    sets.isEmpty() -> Text("No sets on this day.")
                    else -> LazyColumn(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                    ) {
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
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp)
                                        .toggleable(
                                            checked,
                                            enabled = !busy,
                                            role = Role.Checkbox
                                        ) { enabled ->
                                            excluded =
                                                ArrayList(if (enabled) excludedIds - set.id else excludedIds + set.id)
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
            TextButton(onClick = {
                onTransfer(selectedIds, includeTime && canTransferTime,
                    WorkoutCopyDetails(canCopyGroups && settings.copyWorkoutGroups,
                        canCopyNotes && settings.copySetNotes, hasComment && includeComment))
            }, enabled = selectedIds.isNotEmpty() && !busy) {
                Text(if (moving) "Move selected sets" else "Copy selected sets")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Choose another day") } }
    )
}

@Composable
private fun TransferOption(label: String, checked: Boolean, enabled: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChecked)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(label)
    }
}
