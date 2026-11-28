package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.weightUnit
import kotlin.math.round

@Composable
internal fun SetCalculator(settings: AppSettings, estimatedMaxKg: Double?, onDismiss: () -> Unit,
    onApply: (String) -> Unit) {
    val units = settings.unitSystem
    var max by rememberSaveable { mutableStateOf(estimatedMaxKg?.let { editableNumber(units.displayWeight(it)) }.orEmpty()) }
    var percentage by rememberSaveable { mutableStateOf("75") }
    var rounding by rememberSaveable { mutableStateOf(true) }
    val maximum = max.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    val percent = percentage.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 1.0..200.0 }
    val increment = units.displayWeight(settings.weightIncrementKg)
    val weight = if (maximum != null && percent != null) {
        val calculated = maximum * (percent / 100.0)
        (if (rounding) round(calculated / increment) * increment else calculated)
            .takeIf { it.isFinite() && it > 0 }
    } else null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set calculator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(max, { max = it }, label = { Text("One-rep max (${units.weightUnit})") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(percentage, { percentage = it }, label = { Text("Percentage (1–200)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(rounding, { rounding = it })
                    Text("Round to ${editableNumber(increment)} ${units.weightUnit}")
                }
                if (weight != null) Text("Set weight: ${editableNumber(weight)} ${units.weightUnit}")
            }
        },
        confirmButton = {
            TextButton(enabled = weight != null, onClick = {
                weight?.let { onApply(editableNumber(it)) }
            }) { Text("Use weight") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
