package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.*
import com.setly.fitness.domain.settings.*
import java.util.UUID

@Composable
internal fun ExerciseDialog(
    onDismiss: () -> Unit,
    onSave: (Exercise) -> Unit,
    existing: Exercise? = null,
    busy: Boolean = false
) {
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var category by rememberSaveable(existing?.id) { mutableStateOf(existing?.category.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(ExerciseType.WEIGHT_REPS.name) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "New exercise" else "Edit exercise") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
            OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
            Text("Tracking type")
            if (existing != null) Text(existing.type.title)
            else ExerciseType.entries.forEach { option ->
                FilterChip(selected = type == option.name, onClick = { type = option.name }, label = { Text(option.title) })
            }
        }
    }, confirmButton = {
        TextButton(onClick = { onSave(Exercise(existing?.id ?: UUID.randomUUID().toString(), name.trim(), category.trim(), existing?.type ?: ExerciseType.valueOf(type))) },
            enabled = !busy && name.isNotBlank() && category.isNotBlank()) { Text(if (existing == null) "Create" else "Save changes") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

internal fun setDescription(exercise: Exercise?, set: WorkoutSet, units: UnitSystem = UnitSystem.METRIC): String =
    exercise?.type?.fields?.joinToString(" · ") { field ->
        when (field) {
            LogField.WEIGHT -> "${set.weightKg?.let { if (units == UnitSystem.METRIC) it.toString() else editableNumber(units.displayWeight(it)) } ?: "—"} ${units.weightUnit}"
            LogField.REPS -> "${set.reps ?: "—"} reps"
            LogField.DISTANCE -> "${set.distanceKm?.let { if (units == UnitSystem.METRIC) it.toString() else editableNumber(units.displayDistance(it)) } ?: "—"} ${units.distanceUnit}"
            LogField.TIME -> "${set.durationSeconds ?: "—"} seconds"
        }
    } ?: ""
