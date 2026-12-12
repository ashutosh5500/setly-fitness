package com.setly.fitness.feature.log

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.WorkoutGroup
import java.time.LocalDate
import java.util.UUID

@Composable
internal fun WorkoutGroupDialog(
    day: LocalDate, current: WorkoutGroup?, available: List<Exercise>, busy: Boolean,
    initialExerciseIds: List<String> = emptyList(),
    onDismiss: () -> Unit, onSave: (WorkoutGroup) -> Unit, onDelete: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(current?.name.orEmpty()) }
    var selected by rememberSaveable { mutableStateOf<List<String>>(ArrayList(current?.exerciseIds ?: initialExerciseIds)) }
    var autoAdvance by rememberSaveable { mutableStateOf(current?.autoAdvance ?: true) }
    // Kept (not shown) so saving a group doesn't change its stored rest setting; the rest timer is hidden from the UI.
    val startRestTimer = current?.startRestTimer ?: false
    var colour by rememberSaveable { mutableStateOf(current?.colourArgb) }
    val allowed = available.map { it.id }.toSet()
    val selectedIds = selected.filter { it in allowed }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (current == null) "New workout group" else "Edit workout group") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(name, { name = it }, enabled = !busy, singleLine = true, label = { Text("Group name") })
                GroupColourChoice(colour, !busy) { colour = it }
                Text("Select at least two exercises in the order you want to train them.")
                for (exercise in available) {
                    val position = selectedIds.indexOf(exercise.id)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(
                                position >= 0,
                                enabled = !busy,
                                role = Role.Checkbox
                            ) { checked ->
                                selected =
                                    ArrayList(if (checked) selected + exercise.id else selected - exercise.id)
                            }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(position >= 0, onCheckedChange = null, enabled = !busy)
                        Text(if (position < 0) exercise.name else "${position + 1}. ${exercise.name}", Modifier.padding(start = 10.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(autoAdvance, { autoAdvance = it }, enabled = !busy)
                    Text("Advance after logging a set")
                }
                if (current != null) TextButton(onClick = onDelete, enabled = !busy) { Text("Ungroup exercises") }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank() && selectedIds.size >= 2, onClick = {
                onSave(WorkoutGroup(current?.id ?: UUID.randomUUID().toString(), day, name, selectedIds, autoAdvance, startRestTimer, colour))
            }) { Text("Save group") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } }
    )
}

private val groupColours = listOf(
    "Default" to null,
    "Red" to 0xFFD34A4A.toInt(),
    "Orange" to 0xFFDE8636.toInt(),
    "Green" to 0xFF408759.toInt(),
    "Blue" to 0xFF3978BB.toInt(),
    "Purple" to 0xFF8963C2.toInt()
)

@Composable
private fun GroupColourChoice(colour: Int?, enabled: Boolean, onSelect: (Int?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = groupColours.firstOrNull { it.second == colour }?.first ?: "Imported colour"
    Box {
        OutlinedButton(enabled = enabled, onClick = { expanded = true }) {
            GroupColourMarker(colour)
            Text("Group colour: $label")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for ((name, value) in groupColours) {
                DropdownMenuItem(text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GroupColourMarker(value)
                        Text(name)
                    }
                }, onClick = {
                    expanded = false
                    onSelect(value)
                })
            }
        }
    }
}

@Composable
internal fun GroupColourMarker(colour: Int?) {
    if (colour != null) {
        Box(
            Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Color(colour))
        )
        Spacer(Modifier.width(8.dp))
    }
}
