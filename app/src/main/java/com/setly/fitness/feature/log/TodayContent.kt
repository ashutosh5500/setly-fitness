package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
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
import java.time.LocalDate

@Composable
internal fun TodayHeader(date: LocalDate, directional: Boolean, onGuide: () -> Unit, onPrevious: () -> Unit,
    onNext: () -> Unit, onCalendar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 22.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.app_name), Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        TextButton(onClick = onGuide) { Text(stringResource(R.string.welcome_guide)) }
    }
    HorizontalDivider(Modifier.padding(horizontal = 22.dp))
    DateNavigation(date, directional, onPrevious, onNext, onCalendar)
}

@Composable
internal fun TodaySummary(sets: Int, exercises: Int, totals: DailyTrainingTotals?, units: UnitSystem) {
    val colors = MaterialTheme.colorScheme
    Text(stringResource(R.string.today_workout_log), style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold)
    val hasVolume = totals != null && totals.volumeKg > 0
    Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(if (hasVolume) R.string.today_session_volume else R.string.today_session),
                style = MaterialTheme.typography.labelLarge)
            val headline = when {
                hasVolume -> stringResource(R.string.today_volume_value,
                    editableNumber(units.displayWeight(requireNotNull(totals).volumeKg)),
                    stringResource(if (units == UnitSystem.METRIC) R.string.today_kg else R.string.today_lb))
                sets == 0 -> stringResource(R.string.today_no_sets)
                else -> pluralStringResource(R.plurals.today_sets, sets, sets)
            }
            Text(headline, style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold, color = colors.primary)
            val exerciseLabel = pluralStringResource(R.plurals.today_exercises, exercises, exercises)
            val setLabel = pluralStringResource(R.plurals.today_sets, sets, sets)
            Text(when {
                sets == 0 -> stringResource(R.string.today_choose_lift)
                hasVolume -> stringResource(R.string.today_session_counts, exerciseLabel, setLabel, totals?.reps ?: 0)
                else -> exerciseLabel
            }, style = MaterialTheme.typography.bodyLarge)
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
            Text("›", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun TodayActions(busy: Boolean, onAdd: () -> Unit, onCopy: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp)) {
        Button(onAdd, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = MaterialTheme.shapes.large) {
            Text(stringResource(R.string.today_add_exercise), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("→")
        }
        TextButton(onCopy, Modifier.fillMaxWidth(), enabled = !busy) {
            Text(stringResource(R.string.workout_copy_previous_workout))
        }
    }
}
