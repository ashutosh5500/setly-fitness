package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.Exercise

@Composable
internal fun ExerciseActions(exercise: Exercise, enabled: Boolean, onReplace: () -> Unit, onRemove: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = "Actions for ${exercise.name}" }
        ) {
            ReferenceActionIcon("⋮", MaterialTheme.colorScheme.onSurface)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Replace exercise") },
                onClick = { expanded = false; onReplace() }
            )
            DropdownMenuItem(
                text = { Text("Remove from workout") },
                onClick = { expanded = false; onRemove() }
            )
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
