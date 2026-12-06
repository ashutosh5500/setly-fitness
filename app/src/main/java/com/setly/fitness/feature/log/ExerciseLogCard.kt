package com.setly.fitness.feature.log

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.validateSet
import com.setly.fitness.ui.theme.ScreenEdgePadding

/**
 * One exercise in the day's log: a single card with the exercise name on top and its sets listed
 * below, numbered and separated by thin lines. Cards are spaced apart so each exercise reads as one block.
 */
@Composable
internal fun ExerciseLogCard(
    exercise: Exercise?,
    sets: List<WorkoutSet>,
    busy: Boolean,
    settings: AppSettings,
    onOpen: () -> Unit,
    group: ExerciseGroupActions,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
    onToggleComplete: (WorkoutSet) -> Unit,
    horizontalPadding: Dp = ScreenEdgePadding
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 6.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClick = onOpen).padding(start = 16.dp, top = 12.dp, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (settings.showHomeCategoryColors && exercise != null) {
                            Box(Modifier.size(10.dp).background(workoutCategoryColor(exercise.category), CircleShape))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(exercise?.name ?: stringResource(R.string.workout_exercise_fallback),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    val details = buildList {
                        if (settings.showHomeCategories && exercise != null) add(exercise.category)
                        if (settings.showHomeSetCounts) add(pluralStringResource(R.plurals.today_sets, sets.size, sets.size))
                    }
                    if (details.isNotEmpty()) {
                        Text(details.joinToString(" · "), style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant)
                    }
                }
                if (exercise != null) ExerciseActions(exercise, enabled = !busy, group = group, onReplace = onReplace, onRemove = onRemove)
            }
            sets.forEachIndexed { index, set ->
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
                SetLine(index + 1, exercise, set, busy, settings, onOpen = onOpen, onComplete = { onToggleComplete(set) })
            }
        }
    }
}

@Composable
private fun SetLine(number: Int, exercise: Exercise?, set: WorkoutSet, busy: Boolean, settings: AppSettings,
    onOpen: () -> Unit, onComplete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val description = setDescription(exercise, set, settings.unitSystem)
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(number.toString(), Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(description, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (!set.completed) {
                    Text(stringResource(if (set.routinePlanned) R.string.workout_set_planned else R.string.workout_set_pending),
                        style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                }
            }
            if (settings.showCompletedSets) Checkbox(
                checked = set.completed,
                enabled = !busy && exercise != null && validateSet(exercise, set),
                onCheckedChange = { onComplete() },
                modifier = Modifier.semantics { contentDescription = "Complete set: $description" }
            )
        }
        if (set.note.isNotBlank()) {
            Text(set.note, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 48.dp, end = 16.dp, bottom = 12.dp))
        }
    }
}
