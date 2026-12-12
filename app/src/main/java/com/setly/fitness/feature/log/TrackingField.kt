package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.fieldLabel

@Composable
internal fun TrackingField(field: LogField, value: String, settings: AppSettings, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: (String) -> Unit) {
    val integer = field == LogField.REPS || field == LogField.TIME
    val label = settings.unitSystem.fieldLabel(field)
    val step = when (field) {
        LogField.WEIGHT -> settings.unitSystem.displayWeight(settings.weightIncrementKg)
        LogField.DISTANCE -> 0.1
        else -> 1.0
    }
    Column(modifier, horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        BasicTextField(
            value,
            onChange,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics { contentDescription = label },
            textStyle = TextStyle(fontSize = 40.sp, textAlign = TextAlign.Start,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal),
            decorationBox = { input ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart
                ) { input() }
            })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (direction in listOf(-1, 1)) {
                val action = if (direction < 0) "Decrease" else "Increase"
                FilledTonalButton(onClick = {
                    val number = ((value.replace(',', '.').toDoubleOrNull() ?: 0.0) + step * direction).coerceAtLeast(0.0)
                    onChange(if (integer) number.toInt().toString() else editableNumber(number))
                }, enabled = enabled, modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "$action $label" },
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(0.dp)) {
                    Text(if (direction < 0) "−" else "+", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}
