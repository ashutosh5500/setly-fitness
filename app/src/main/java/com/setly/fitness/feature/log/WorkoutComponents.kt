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
import java.util.UUID

@Composable
internal fun ExerciseDialog(onDismiss: () -> Unit, onSave: (Exercise) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(ExerciseType.WEIGHT_REPS.name) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("New exercise") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
            OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
            Text("Tracking type")
            ExerciseType.entries.forEach { option ->
                FilterChip(selected = type == option.name, onClick = { type = option.name }, label = { Text(option.title) })
            }
        }
    }, confirmButton = {
        TextButton(onClick = { onSave(Exercise(UUID.randomUUID().toString(), name.trim(), category.trim(), ExerciseType.valueOf(type))) },
            enabled = name.isNotBlank() && category.isNotBlank()) { Text("Create") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

internal fun setDescription(exercise: Exercise?, set: WorkoutSet): String =
    exercise?.type?.fields?.joinToString(" · ") { field ->
        when (field) {
            LogField.WEIGHT -> "${set.weightKg} kgs"
            LogField.REPS -> "${set.reps} reps"
            LogField.DISTANCE -> "${set.distanceKm} km"
            LogField.TIME -> "${set.durationSeconds} seconds"
        }
    } ?: ""
