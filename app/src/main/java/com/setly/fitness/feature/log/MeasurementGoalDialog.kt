package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.GoalDirection

@Composable
internal fun MeasurementGoalDialog(
    initial: String,
    initialDirection: GoalDirection,
    unit: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onRemove: (() -> Unit)?,
    onSave: (Double, GoalDirection) -> Unit
) {
    var input by rememberSaveable { mutableStateOf(initial) }
    var direction by rememberSaveable { mutableStateOf(initialDirection) }
    val target = input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (onRemove == null) "Set measurement goal" else "Edit measurement goal",
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(input, { input = it }, label = { Text("Target ($unit)") },
                    enabled = !busy, singleLine = true, isError = input.isNotBlank() && target == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                GoalDirection.entries.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(
                                direction == option,
                                enabled = !busy,
                                role = Role.RadioButton
                            ) {
                                direction = option
                            }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = direction == option, onClick = null, enabled = !busy)
                        Text(option.label, Modifier.padding(start = 8.dp))
                    }
                }
                if (onRemove != null) TextButton(onClick = onRemove, enabled = !busy) { Text("Remove goal") }
            }
        },
        confirmButton = {
            Button(enabled = !busy && target != null, onClick = { target?.let { onSave(it, direction) } }) {
                Text("Save goal")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } }
    )
}
