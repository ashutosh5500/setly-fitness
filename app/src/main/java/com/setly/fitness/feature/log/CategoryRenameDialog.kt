package com.setly.fitness.feature.log

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@Composable
internal fun CategoryRenameDialog(
    original: String,
    categories: Set<String>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by rememberSaveable(original) { mutableStateOf(original) }
    val destination = name.trim()
    val changed = destination.isNotEmpty() && destination != original
    val merge = changed && destination in categories

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Rename $original") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                enabled = !busy,
                singleLine = true,
                label = { Text("Category name") },
                supportingText = {
                    if (merge) Text("All exercises in $original will move to $destination, including hidden exercises.")
                }
            )
        },
        confirmButton = {
            TextButton(enabled = changed && !busy, onClick = { onSave(destination) }) {
                Text(if (merge) "Merge categories" else "Rename")
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}
