package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayDistance
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.distanceUnit
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.weightUnit
import java.util.UUID

@Composable
internal fun ExerciseDialog(
    exercises: List<Exercise>,
    initialCategory: String = "",
    onDismiss: () -> Unit,
    onSave: (Exercise) -> Unit,
    existing: Exercise? = null,
    busy: Boolean = false
) {
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var category by rememberSaveable(existing?.id) { mutableStateOf(existing?.category ?: initialCategory) }
    val categories = remember(exercises) { exercises.map { it.category }.filter { it.isNotBlank() }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER) }
    var custom by rememberSaveable(existing?.id) { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var customName by rememberSaveable { mutableStateOf("") }
    val selectedCategory = if (custom) customName else category
    var type by rememberSaveable { mutableStateOf(ExerciseType.WEIGHT_REPS.name) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "New exercise" else "Edit exercise") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
            Box {
                OutlinedButton(onClick = { expanded = true }, enabled = !busy) {
                    Text("Category: ${if (custom) "Custom category" else category.ifBlank { "Select category" }} ▾")
                }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    categories.forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { category = option; custom = false; expanded = false })
                    }
                    DropdownMenuItem(text = { Text("Custom category…") }, onClick = { custom = true; expanded = false })
                }
            }
            if (custom) OutlinedTextField(customName, { customName = it }, label = { Text("Custom category name") }, singleLine = true)
            Text("Tracking type")
            if (existing != null) Text(existing.type.title)
            else ExerciseType.entries.forEach { option ->
                FilterChip(selected = type == option.name, onClick = { type = option.name }, label = { Text(option.title) })
            }
        }
    }, confirmButton = {
        TextButton(onClick = { onSave(Exercise(existing?.id ?: UUID.randomUUID().toString(), name.trim(), selectedCategory.trim(), existing?.type ?: ExerciseType.valueOf(type))) },
            enabled = !busy && name.isNotBlank() && selectedCategory.isNotBlank()) { Text(if (existing == null) "Create" else "Save changes") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

internal fun setDescription(exercise: Exercise?, set: WorkoutSet, units: UnitSystem = UnitSystem.METRIC): String =
    if (exercise?.type == ExerciseType.WEIGHT_REPS) {
        val weight = set.weightKg?.let { if (units == UnitSystem.METRIC) it.toString().removeSuffix(".0") else editableNumber(units.displayWeight(it)) } ?: "—"
        "$weight ${LogField.WEIGHT.columnTitle(units)} × ${set.reps ?: "—"}"
    } else exercise?.type?.fields?.joinToString(" · ") { field ->
        when (field) {
            LogField.WEIGHT -> "${set.weightKg?.let { if (units == UnitSystem.METRIC) it.toString() else editableNumber(units.displayWeight(it)) } ?: "—"} ${units.weightUnit}"
            LogField.REPS -> "${set.reps ?: "—"} reps"
            LogField.DISTANCE -> "${set.distanceKm?.let { if (units == UnitSystem.METRIC) it.toString() else editableNumber(units.displayDistance(it)) } ?: "—"} ${units.distanceUnit}"
            LogField.TIME -> "${set.durationSeconds ?: "—"} seconds"
        }
    } ?: ""
