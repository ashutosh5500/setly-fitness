package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
import com.setly.fitness.domain.DailyTrainingTotals
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.ui.theme.ScreenEdgePadding
import java.time.LocalDate

/** The top of the Today log: just the date, with day arrows. Tap the date to pick another day. */
@Composable
internal fun TodayHeader(date: LocalDate, directional: Boolean, onPrevious: () -> Unit,
    onNext: () -> Unit, onCalendar: () -> Unit) {
    DateNavigation(date, directional, onPrevious, onNext, onCalendar)
}

/** Shown once something is logged: the day's totals, with volume as the headline number. */
@Composable
internal fun TodaySummary(sets: Int, exercises: Int, totals: DailyTrainingTotals?, units: UnitSystem) {
    val colors = MaterialTheme.colorScheme
    val hasVolume = totals != null && totals.volumeKg > 0
    Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(if (hasVolume) R.string.today_session_volume else R.string.today_session),
                style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            val headline = if (hasVolume) {
                stringResource(R.string.today_volume_value,
                    editableNumber(units.displayWeight(requireNotNull(totals).volumeKg)),
                    stringResource(if (units == UnitSystem.METRIC) R.string.today_kg else R.string.today_lb))
            } else pluralStringResource(R.plurals.today_sets, sets, sets)
            Text(headline, style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold, color = colors.primary)
            val exerciseLabel = pluralStringResource(R.plurals.today_exercises, exercises, exercises)
            val setLabel = pluralStringResource(R.plurals.today_sets, sets, sets)
            Text(if (hasVolume) {
                stringResource(R.string.today_session_counts, exerciseLabel, setLabel, totals?.reps ?: 0)
            } else exerciseLabel, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Nothing logged on this day: say so, say what to do, and offer the one alternative (a routine). */
@Composable
internal fun TodayEmpty(onRoutines: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ScreenEdgePadding, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.today_no_sets), style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.today_empty_hint), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.padding(top = 16.dp)) {
            TodayShortcut(R.string.workout_routines, R.string.today_use_routine, onRoutines)
        }
    }
}

@Composable
internal fun TodayShortcut(title: Int, detail: Int, onClick: () -> Unit) {
    Surface(onClick, color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Pinned at the bottom of the Today log: the one main action, plus a quiet secondary one. */
@Composable
internal fun TodayActions(busy: Boolean, onAdd: () -> Unit, onCopy: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenEdgePadding, vertical = 4.dp)) {
        Button(onAdd, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = MaterialTheme.shapes.large) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.today_add_exercise), Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        TextButton(onCopy, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) {
            Text(stringResource(R.string.workout_copy_previous_workout))
        }
    }
}
