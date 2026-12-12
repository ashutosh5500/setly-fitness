package com.setly.fitness.feature.log

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise

/** A group an exercise can be added or moved to. */
internal data class GroupChoice(val id: String, val name: String, val colourArgb: Int?)

/** What the exercise menu needs to offer grouping: where the exercise is now and what it can do. */
internal data class ExerciseGroupActions(
    val inGroup: Boolean,
    val otherGroups: List<GroupChoice>,
    val canStartGroup: Boolean,
    val onJoin: (groupId: String) -> Unit,
    val onNewGroup: () -> Unit,
    val onLeave: () -> Unit
)

private enum class ExerciseMenu { Closed, Main, Groups }

@Composable
internal fun ExerciseActions(exercise: Exercise, enabled: Boolean, group: ExerciseGroupActions,
    onReplace: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(ExerciseMenu.Closed) }
    val close = { menu = ExerciseMenu.Closed }
    val canGroup = group.inGroup || group.otherGroups.isNotEmpty() || group.canStartGroup
    Box {
        IconButton(
            onClick = { menu = ExerciseMenu.Main },
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = "Actions for ${exercise.name}" }
        ) {
            Icon(Icons.Filled.MoreVert, contentDescription = null)
        }
        DropdownMenu(menu == ExerciseMenu.Main, onDismissRequest = close) {
            if (canGroup) DropdownMenuItem(
                text = { Text(stringResource(if (group.inGroup) R.string.workout_group_move else R.string.workout_group_add)) },
                onClick = { menu = ExerciseMenu.Groups }
            )
            DropdownMenuItem(
                text = { Text("Replace exercise") },
                onClick = { close(); onReplace() }
            )
            DropdownMenuItem(
                text = { Text("Remove from workout") },
                onClick = { close(); onRemove() }
            )
        }
        DropdownMenu(menu == ExerciseMenu.Groups, onDismissRequest = close) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.workout_group_back)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                onClick = { menu = ExerciseMenu.Main }
            )
            HorizontalDivider()
            group.otherGroups.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.name) },
                    leadingIcon = {
                        Box(
                            Modifier
                                .size(12.dp)
                                .background(
                                    choice.colourArgb?.let(::Color)
                                        ?: MaterialTheme.colorScheme.primary, CircleShape
                                )
                        )
                    },
                    onClick = { close(); group.onJoin(choice.id) }
                )
            }
            if (group.inGroup) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_group_leave)) },
                    onClick = { close(); group.onLeave() }
                )
            } else {
                DropdownMenuItem(
                    text = { Text(stringResource(if (group.canStartGroup) R.string.workout_group_new else R.string.workout_group_new_needs_another)) },
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    enabled = group.canStartGroup,
                    onClick = { close(); group.onNewGroup() }
                )
            }
        }
    }
}

@Composable
internal fun ReplaceExerciseDialog(
    exercise: Exercise,
    candidates: List<Exercise>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onReplace: (Exercise) -> Unit
) {
    var selectedId by rememberSaveable(exercise.id) { mutableStateOf<String?>(null) }
    val selected = candidates.find { it.id == selectedId }
    var search by rememberSaveable(exercise.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Replace ${exercise.name}") },
        text = {
            if (selected != null) {
                Text("Move this day's sets to ${selected.name}? Existing sets for ${selected.name} will be kept.")
            } else if (candidates.isEmpty()) {
                Text("Add another exercise that tracks ${exercise.type.title.lowercase()} to use as a replacement.")
            } else {
                Box(Modifier.heightIn(max = 360.dp)) {
                    ExerciseLibrary(candidates, "", search, { search = it }, {}, browseCategories = false) {
                        selectedId = it.id
                    }
                }
            }
        },
        confirmButton = {
            if (selected != null) {
                TextButton(enabled = !busy, onClick = { onReplace(selected) }) { Text("Replace") }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}
