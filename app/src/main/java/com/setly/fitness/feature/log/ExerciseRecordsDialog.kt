package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExercisePersonalRecord
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.weightUnit
import java.time.LocalDate

@Composable
internal fun ExerciseRecordsDialog(records: List<ExercisePersonalRecord>, exercise: Exercise, units: UnitSystem,
    onDismiss: () -> Unit, onOpenDay: (LocalDate) -> Unit) {
    var estimated by rememberSaveable { mutableStateOf(false) }
    val results = if (estimated) records.filter { it.estimatedBestKg != null } else records.filter { it.exactRepBest }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Personal records") },
        text = {
            Column {
                TextButton(onClick = { estimated = !estimated }) {
                    Text(if (estimated) "Estimated 1RM ▾" else "Weight by rep count ▾")
                }
                if (results.isEmpty()) Text("No records for ${exercise.name}.")
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(results.asReversed(), key = { it.set.id }) { record ->
                        TextButton(onClick = { onOpenDay(record.set.date) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(record.set.date.toString())
                                val value = record.estimatedBestKg
                                Text(if (estimated && value != null)
                                    "${editableNumber(units.displayWeight(value))} ${units.weightUnit}"
                                else setDescription(exercise, record.set, units))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
