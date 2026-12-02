package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.validateSet
import com.setly.fitness.ui.theme.ReferenceAccent
import java.time.LocalDate

@Composable
internal fun WorkoutToolbar(title: String, canGoBack: Boolean, onBack: () -> Unit,
    onCalendar: (() -> Unit)?, onAdd: (() -> Unit)?, onSettings: () -> Unit, onShare: (() -> Unit)?,
    onGoals: (() -> Unit)?, onAnalysis: (() -> Unit)?, onBodyTracker: (() -> Unit)?, onRoutines: (() -> Unit)?, onTimer: (() -> Unit)?, onPlates: (() -> Unit)?, onSetCalculator: (() -> Unit)?, onRecords: (() -> Unit)?,
    onCopyThis: (() -> Unit)?, onMoveThis: (() -> Unit)?, onComment: (() -> Unit)?, onWorkoutTime: (() -> Unit)?,
    onToday: (() -> Unit)? = null) {
    var menu by remember { mutableStateOf(false) }
    val foreground = MaterialTheme.colorScheme.onSurface
    if (onToday != null) HorizontalDivider(Modifier.padding(horizontal = 22.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).background(MaterialTheme.colorScheme.surfaceContainer),
        verticalAlignment = Alignment.CenterVertically) {
        if (onToday != null) {
            TodayTab("▤", R.string.today_log_tab, onToday, Modifier.weight(1f), selected = true)
            TodayTab("◷", R.string.today_history_tab, requireNotNull(onCalendar), Modifier.weight(1f))
            TodayTab("▥", R.string.today_progress_tab, requireNotNull(onAnalysis), Modifier.weight(1f))
        } else {
            if (canGoBack) ToolbarAction("‹", stringResource(R.string.navigate_up), onBack)
            else Spacer(Modifier.width(16.dp))
            Text(title, color = foreground, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            onCalendar?.let { action ->
                val description = stringResource(R.string.workout_calendar_description)
                IconButton(onClick = action, modifier = Modifier.semantics { contentDescription = description }) {
                    Canvas(Modifier.size(24.dp)) {
                        val stroke = 2.dp.toPx()
                        drawRect(foreground, topLeft = androidx.compose.ui.geometry.Offset(stroke, stroke * 2),
                            size = androidx.compose.ui.geometry.Size(size.width - stroke * 2, size.height - stroke * 3),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                        drawLine(foreground, androidx.compose.ui.geometry.Offset(stroke, size.height * .4f),
                            androidx.compose.ui.geometry.Offset(size.width - stroke, size.height * .4f), stroke)
                    }
                }
            }
            if (onAdd != null) ToolbarAction("+", stringResource(R.string.workout_add_exercise_description), onAdd)
        }
        Box(if (onToday != null) Modifier.weight(1f) else Modifier) {
            if (onToday != null) {
                val overflow = stringResource(R.string.workout_overflow_description)
                TodayTab("⚙", R.string.today_more_tab, { menu = true },
                    Modifier.fillMaxWidth().semantics { contentDescription = overflow })
            } else ToolbarAction("⋮", stringResource(R.string.workout_overflow_description)) { menu = true }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                if (onAnalysis != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_analysis)) }, onClick = { menu = false; onAnalysis() }
                )
                if (onGoals != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_exercise_goals)) }, onClick = { menu = false; onGoals() }
                )
                if (onBodyTracker != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_body_tracker)) }, onClick = { menu = false; onBodyTracker() }
                )
                if (onRoutines != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_routines)) }, onClick = { menu = false; onRoutines() }
                )
                if (onRecords != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_personal_records)) }, onClick = { menu = false; onRecords() }
                )
                if (onSetCalculator != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_set_calculator)) }, onClick = { menu = false; onSetCalculator() }
                )
                if (onPlates != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_plate_calculator)) }, onClick = { menu = false; onPlates() }
                )
                if (onWorkoutTime != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_time_workout)) }, onClick = { menu = false; onWorkoutTime() }
                )
                if (onTimer != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.workout_rest_timer)) }, onClick = { menu = false; onTimer() }
                )
                if (onCopyThis != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.workout_copy_this_workout)) },
                        onClick = { menu = false; onCopyThis() }
                    )
                }
                if (onMoveThis != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.workout_move_this_workout)) },
                        onClick = { menu = false; onMoveThis() }
                    )
                }
                if (onComment != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.workout_workout_comment)) },
                        onClick = { menu = false; onComment() }
                    )
                }
                if (onShare != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.workout_share_workout)) },
                        onClick = { menu = false; onShare() }
                    )
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.settings_title)) }, onClick = { menu = false; onSettings() })
            }
        }
    }
}

@Composable
private fun TodayTab(symbol: String, title: Int, onClick: () -> Unit, modifier: Modifier, selected: Boolean = false) {
    TextButton(onClick, modifier.heightIn(min = 56.dp), contentPadding = PaddingValues(4.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(symbol, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.clearAndSetSemantics {})
            Text(stringResource(title), style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ToolbarAction(symbol: String, description: String, action: () -> Unit) {
    TextButton(onClick = action, modifier = Modifier.size(48.dp).semantics { contentDescription = description },
        contentPadding = PaddingValues(0.dp)) { ReferenceActionIcon(symbol, MaterialTheme.colorScheme.onSurface) }
}

@Composable
internal fun DateNavigation(date: LocalDate, previous: () -> Unit, next: () -> Unit, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(14.dp)),
        verticalAlignment = Alignment.CenterVertically) {
        TextButton(previous, modifier = Modifier.width(56.dp).semantics { contentDescription = "Previous Day" }) {
            Text("‹", color = ReferenceAccent, fontSize = 32.sp)
        }
        Text(if (date == LocalDate.now()) "TODAY" else date.toString(), color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).clickable(onClick = choose).padding(12.dp))
        TextButton(next, modifier = Modifier.width(56.dp).semantics { contentDescription = "Next Day" }) {
            Text("›", color = ReferenceAccent, fontSize = 32.sp)
        }
    }
}

@Composable
internal fun SetRow(exercise: Exercise?, set: WorkoutSet, busy: Boolean, settings: AppSettings, onComplete: () -> Unit, onSelect: () -> Unit, personalRecord: Boolean = false) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(setDescription(exercise, set, settings.unitSystem), fontSize = 18.sp)
            if (personalRecord) Text(stringResource(R.string.workout_personal_record), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary)
            if (!set.completed) {
                Text(if (set.routinePlanned) "Planned" else "Pending", style = MaterialTheme.typography.labelSmall)
            }
        }
        if (settings.showCompletedSets) Checkbox(checked = set.completed,
            enabled = !busy && exercise != null && validateSet(exercise, set), onCheckedChange = { onComplete() },
            modifier = Modifier.semantics { contentDescription = "Complete set: ${setDescription(exercise, set, settings.unitSystem)}" })
    }
    if (set.note.isNotBlank()) Text(set.note, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp))
    HorizontalDivider()
}
