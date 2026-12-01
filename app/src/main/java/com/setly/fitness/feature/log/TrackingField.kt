package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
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
import com.setly.fitness.domain.settings.*
import com.setly.fitness.ui.theme.ReferenceAccent

@Composable
internal fun TrackingField(field: LogField, value: String, settings: AppSettings, onChange: (String) -> Unit) {
    val integer = field == LogField.REPS || field == LogField.TIME
    val step = when (field) { LogField.WEIGHT -> settings.unitSystem.displayWeight(settings.weightIncrementKg); LogField.DISTANCE -> 0.1; else -> 1.0 }
    Column(Modifier.padding(bottom = 16.dp)) {
        Text(settings.unitSystem.fieldLabel(field).replace("Weight (kg)", "WEIGHT (kgs)").replace("Weight (lbs)", "WEIGHT (lbs)").let { if (field == LogField.WEIGHT) it else it.uppercase() }, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        HorizontalDivider(color = ReferenceAccent, thickness = 2.dp)
        Row(Modifier.fillMaxWidth().height(68.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Button(modifier = Modifier.size(48.dp, 40.dp), contentPadding = PaddingValues(0.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(1.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f), contentColor = MaterialTheme.colorScheme.onSurface),
                onClick = {
                val n = ((value.replace(',', '.').toDoubleOrNull() ?: 0.0) - step).coerceAtLeast(0.0)
                onChange(if (integer) n.toInt().toString() else editableNumber(n))
            }) { Text("−", fontSize = 32.sp) }
            BasicTextField(value, onChange, modifier = Modifier.padding(horizontal = 8.dp).width(104.dp)
                .semantics { contentDescription = settings.unitSystem.fieldLabel(field) },
                textStyle = TextStyle(fontSize = 26.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(ReferenceAccent), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal),
                decorationBox = { inner -> Column { Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) { inner() }; HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = .35f)) } })
            Button(modifier = Modifier.size(48.dp, 40.dp), contentPadding = PaddingValues(0.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(1.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f), contentColor = MaterialTheme.colorScheme.onSurface),
                onClick = {
                val n = (value.replace(',', '.').toDoubleOrNull() ?: 0.0) + step
                onChange(if (integer) n.toInt().toString() else editableNumber(n))
            }) { Text("+", fontSize = 32.sp) }
        }
    }
}
