package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.setly.fitness.R
import com.setly.fitness.ui.theme.ScreenEdgePadding
import java.time.LocalDate

@Composable
internal fun WorkoutToolbar(title: String, canGoBack: Boolean, onBack: () -> Unit,
    onCalendar: (() -> Unit)?, onAdd: (() -> Unit)?, onSettings: () -> Unit, onShare: (() -> Unit)?,
    onGoals: (() -> Unit)?, onAnalysis: (() -> Unit)?, onBodyTracker: (() -> Unit)?, onRoutines: (() -> Unit)?, onTimer: (() -> Unit)?, onPlates: (() -> Unit)?, onSetCalculator: (() -> Unit)?, onRecords: (() -> Unit)?,
    onCopyThis: (() -> Unit)?, onMoveThis: (() -> Unit)?, onComment: (() -> Unit)?, onWorkoutTime: (() -> Unit)?,
    onToday: (() -> Unit)? = null, onExerciseHistory: (() -> Unit)? = null, onExerciseProgress: (() -> Unit)? = null) {
    var menu by remember { mutableStateOf(false) }
    val foreground = MaterialTheme.colorScheme.onSurface
    if (onToday != null) HorizontalDivider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer),
        verticalAlignment = Alignment.CenterVertically) {
        if (onToday != null) {
            TodayTab(rememberVectorPainter(Icons.AutoMirrored.Filled.List), R.string.today_log_tab, onToday, Modifier.weight(1f), selected = true)
            TodayTab(rememberVectorPainter(Icons.Filled.DateRange), R.string.today_history_tab, requireNotNull(onCalendar), Modifier.weight(1f))
            TodayTab(painterResource(R.drawable.ic_tab_progress), R.string.today_progress_tab, requireNotNull(onAnalysis), Modifier.weight(1f))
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
                TodayTab(rememberVectorPainter(Icons.Filled.MoreVert), R.string.today_more_tab, { menu = true },
                    Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = overflow })
            } else ToolbarAction("⋮", stringResource(R.string.workout_overflow_description)) { menu = true }
            val actions = listOfNotNull(
                onExerciseHistory?.let { TrainingTool(R.string.detail_history, null, it) },
                onExerciseProgress?.let { TrainingTool(R.string.detail_progress, null, it) },
                onBodyTracker?.let { TrainingTool(R.string.workout_body_tracker, R.string.more_body_detail, it) },
                onPlates?.let { TrainingTool(R.string.workout_plate_calculator, R.string.more_plates_detail, it) },
                TrainingTool(R.string.settings_title, R.string.more_settings_detail, onSettings),
                onRoutines?.let { TrainingTool(R.string.workout_routines, R.string.today_use_routine, it) },
                onAnalysis?.let { TrainingTool(R.string.workout_analysis, R.string.today_volume_records, it) },
                onGoals?.let { TrainingTool(R.string.workout_exercise_goals, null, it) },
                onRecords?.let { TrainingTool(R.string.workout_personal_records, null, it) },
                onSetCalculator?.let { TrainingTool(R.string.workout_set_calculator, null, it) },
                onWorkoutTime?.let { TrainingTool(R.string.workout_time_workout, null, it) },
                onTimer?.let { TrainingTool(R.string.workout_rest_timer, null, it) },
                onCopyThis?.let { TrainingTool(R.string.workout_copy_this_workout, null, it) },
                onMoveThis?.let { TrainingTool(R.string.workout_move_this_workout, null, it) },
                onComment?.let { TrainingTool(R.string.workout_workout_comment, null, it) },
                onShare?.let { TrainingTool(R.string.workout_share_workout, null, it) },
            )
            if (onToday != null) {
                if (menu) TrainingTools(actions, onDismiss = { menu = false })
            } else DropdownMenu(menu, onDismissRequest = { menu = false }) {
                actions.forEach { action ->
                    DropdownMenuItem(text = { Text(stringResource(action.title)) },
                        onClick = { menu = false; action.open() })
                }
            }
        }
    }
}

private data class TrainingTool(val title: Int, val detail: Int?, val open: () -> Unit)

@Composable
private fun TrainingTools(actions: List<TrainingTool>, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 22.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolbarAction("‹", stringResource(R.string.navigate_up), onDismiss)
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider()
                LazyColumn(
                    Modifier
                        .weight(1f)
                        .testTag("training-tools"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 14.dp)) {
                    item {
                        Text(stringResource(R.string.more_training_tools), style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold)
                    }
                    items(actions, key = { it.title }) { tool ->
                        val open = { onDismiss(); tool.open() }
                        val detail = tool.detail
                        if (detail != null) TodayShortcut(tool.title, detail, open)
                        else Surface(onClick = open, modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(tool.title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text("›")
                            }
                        }
                    }
                }
                Button(
                    onDismiss, Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .heightIn(min = 56.dp),
                    shape = MaterialTheme.shapes.large) {
                    Text(stringResource(R.string.more_back_workout), Modifier.weight(1f))
                    Text("→")
                }
            }
        }
    }
}

@Composable
private fun TodayTab(icon: Painter, title: Int, onClick: () -> Unit, modifier: Modifier, selected: Boolean = false) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    TextButton(onClick, modifier.heightIn(min = 56.dp), contentPadding = PaddingValues(4.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = tint)
            Text(stringResource(title), style = MaterialTheme.typography.labelLarge,
                color = tint, textAlign = TextAlign.Center,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

@Composable
private fun ToolbarAction(symbol: String, description: String, action: () -> Unit) {
    TextButton(
        onClick = action, modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = description },
        contentPadding = PaddingValues(0.dp)) { ReferenceActionIcon(symbol, MaterialTheme.colorScheme.onSurface) }
}

@Composable
internal fun DateNavigation(date: LocalDate, directional: Boolean, previous: () -> Unit, next: () -> Unit, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenEdgePadding - 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(previous) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.today_previous_day),
                tint = colors.primary)
        }
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .contentEntrance(
                    date,
                    200
                ) { old, new -> if (directional) new.compareTo(old) else 0 }
                .clickable(onClick = choose),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.today_pick_date),
                modifier = Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(dayLabel(date), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(next) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.today_next_day),
                tint = colors.primary)
        }
    }
}

/** "Today", "Yesterday", "Tomorrow", otherwise a short weekday and date such as "Sat, 5 Dec". */
@Composable
private fun dayLabel(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> stringResource(R.string.today_date_today)
        today.minusDays(1) -> stringResource(R.string.today_date_yesterday)
        today.plusDays(1) -> stringResource(R.string.today_date_tomorrow)
        else -> {
            val skeleton = if (date.year == today.year) "EEEdMMM" else "EEEdMMMyyyy"
            val pattern = android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), skeleton)
            date.format(java.time.format.DateTimeFormatter.ofPattern(pattern))
        }
    }
}
