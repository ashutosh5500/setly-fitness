package com.setly.fitness.feature.log

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayDistance
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.distanceUnit
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.validateSet

internal fun LogField.columnTitle(units: UnitSystem): String = when (this) {
    LogField.WEIGHT -> if (units == UnitSystem.IMPERIAL) "lbs" else "kg"
    LogField.DISTANCE -> units.distanceUnit
    else -> label
}

internal fun LogField.loggedValue(set: WorkoutSet, units: UnitSystem): String = when (this) {
    LogField.WEIGHT -> set.weightKg?.let { editableNumber(units.displayWeight(it)) }
    LogField.DISTANCE -> set.distanceKm?.let { editableNumber(units.displayDistance(it)) }
    LogField.REPS -> set.reps?.toString()
    LogField.TIME -> set.durationSeconds?.toString()
} ?: "—"

@Composable
internal fun SessionSetLine(number: String, previous: String, values: List<String>,
    modifier: Modifier = Modifier, active: Boolean = false, muted: Boolean = false, header: Boolean = false,
    status: @Composable () -> Unit = {}) {
    val outlineColor = androidx.compose.animation.animateColorAsState(
        if (active) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
        androidx.compose.animation.core.tween(FEEDBACK_MS), label = "Editable set"
    )
    val outline = Modifier.border(1.dp, outlineColor.value, MaterialTheme.shapes.small)
    val color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val background = if (header) Modifier else Modifier.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
    Row(modifier.fillMaxWidth().then(background).then(outline).heightIn(min = 48.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(number, Modifier.weight(.65f), color = color, style = MaterialTheme.typography.bodyMedium)
        Text(previous, Modifier.weight(1.6f), color = color, style = MaterialTheme.typography.bodyMedium)
        values.forEach { Text(it, Modifier.weight(1f), color = color, textAlign = TextAlign.Center) }
        Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
            if (header) Text(stringResource(R.string.logger_status_heading), style = MaterialTheme.typography.labelMedium) else status()
        }
    }
}

@Composable
internal fun LoggedSessionSet(index: Int, previous: String, exercise: Exercise, set: WorkoutSet,
    settings: AppSettings, editing: Boolean, busy: Boolean, record: Boolean,
    onSelect: () -> Unit, onComplete: () -> Unit) {
    val description = setDescription(exercise, set, settings.unitSystem)
    SessionSetLine(index.toString(), previous, exercise.type.fields.map { it.loggedValue(set, settings.unitSystem) },
        Modifier.clickable(enabled = !busy, onClick = onSelect).semantics { text = AnnotatedString(description) },
        active = editing, muted = set.completed && !editing) {
        if (settings.showCompletedSets) Checkbox(set.completed, { onComplete() },
            enabled = !busy && validateSet(exercise, set),
            modifier = Modifier.semantics { contentDescription = "Complete set: $description" })
        else androidx.compose.animation.AnimatedVisibility(set.completed, enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(FEEDBACK_MS)), exit = androidx.compose.animation.fadeOut()) { Text("✓") }
    }
    if (record) Text(stringResource(R.string.workout_personal_record), color = MaterialTheme.colorScheme.primary)
    if (!set.completed) Text(if (set.routinePlanned) "Planned" else "Pending", style = MaterialTheme.typography.bodyMedium)
    if (set.note.isNotBlank()) Text(set.note, style = MaterialTheme.typography.bodyMedium)
}
