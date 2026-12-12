package com.setly.fitness.feature.log

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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

/**
 * One logged set on the logging screen: number, the set as large text, and what you did in the
 * same set last time underneath. Tap to edit it; while editing, a Delete action appears below.
 */
@Composable
internal fun LoggedSetRow(number: Int, lastTime: String?, exercise: Exercise, set: WorkoutSet,
    settings: AppSettings, editing: Boolean, busy: Boolean, record: Boolean,
    onSelect: () -> Unit, onComplete: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val description = setDescription(exercise, set, settings.unitSystem)
    val outline = androidx.compose.animation.animateColorAsState(
        if (editing) colors.primary else androidx.compose.ui.graphics.Color.Transparent,
        androidx.compose.animation.core.tween(FEEDBACK_MS), label = "Editing set"
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer, MaterialTheme.shapes.medium)
            .border(2.dp, outline.value, MaterialTheme.shapes.medium)
            .clickable(enabled = !busy, onClick = onSelect)) {
        Row(
            Modifier
                .heightIn(min = 56.dp)
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(number.toString(), Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(description, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    color = if (set.completed || editing) colors.onSurface else colors.onSurfaceVariant)
                val details = listOfNotNull(
                    if (record) stringResource(R.string.workout_personal_record) else null,
                    if (!set.completed) stringResource(if (set.routinePlanned) R.string.workout_set_planned else R.string.workout_set_pending) else null,
                    lastTime?.let { stringResource(R.string.logger_last_time_short, it) }
                )
                if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                    color = if (record) colors.primary else colors.onSurfaceVariant)
                if (set.note.isNotBlank()) Text(set.note, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            if (settings.showCompletedSets) Checkbox(set.completed, { onComplete() },
                enabled = !busy && validateSet(exercise, set),
                modifier = Modifier.semantics { contentDescription = "Complete set: $description" })
            else if (set.completed) Icon(Icons.Filled.Check, contentDescription = null, tint = colors.primary,
                modifier = Modifier.padding(12.dp))
        }
        if (editing) TextButton(onClick = onDelete, enabled = !busy,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
            modifier = Modifier.padding(start = 40.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.workout_delete_set))
        }
    }
}
