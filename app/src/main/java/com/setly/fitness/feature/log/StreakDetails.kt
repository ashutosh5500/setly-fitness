package com.setly.fitness.feature.log

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.setly.fitness.R
import com.setly.fitness.domain.WorkoutStreak
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private val milestones = listOf(1, 4, 8, 12, 26, 52)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StreakDetails(
    state: WorkoutStreak,
    today: LocalDate,
    busy: Boolean,
    close: () -> Unit,
    save: (LocalDate, Int) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val days = (0L..6L).map(state.start::plusDays)
    val count = days.count { it in state.days }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(close) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_up))
                    }
                    Text(stringResource(R.string.streak_title), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold)
                }
                Column(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth().weight(1f)
                        .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Sparky(Modifier.size(64.dp), count >= state.goal)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(pluralStringResource(R.plurals.streak_weeks, state.weeks, state.weeks),
                                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                                        color = colors.primary)
                                    Text(if (count >= state.goal) stringResource(R.string.streak_reached)
                                        else stringResource(R.string.streak_this_week, count, state.goal),
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Row { days.forEach { WeekMarker(it, it in state.days) } }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stat(stringResource(R.string.streak_best_short),
                            pluralStringResource(R.plurals.streak_duration, state.best, state.best))
                        Stat(stringResource(R.string.streak_freezes_short),
                            stringResource(R.string.streak_freeze_count, state.freezes))
                        IconButton({ info = true }) {
                            Icon(Icons.Filled.Info, stringResource(R.string.streak_info))
                        }
                    }
                    Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StreakMonth(state, today)
                        }
                    }
                    Surface(onClick = { editing = true }, shape = MaterialTheme.shapes.large,
                        color = colors.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.streak_weekly_goal), fontWeight = FontWeight.Bold)
                                if (state.nextGoal != state.goal) {
                                    Text(stringResource(R.string.streak_next_summary, state.nextGoal),
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Text(stringResource(R.string.streak_day_count, state.goal))
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Filled.Edit, null, Modifier.size(20.dp), tint = colors.primary)
                        }
                    }
                    Text(stringResource(R.string.streak_milestones), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        milestones.forEach { target ->
                            val reached = state.best >= target
                            val label = stringResource(if (reached) R.string.streak_earned else R.string.streak_locked, target)
                            Surface(Modifier.weight(1f).clearAndSetSemantics { contentDescription = label },
                                color = if (reached) colors.primary else colors.surfaceContainer,
                                shape = MaterialTheme.shapes.medium) {
                                Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(target.toString(), fontWeight = FontWeight.Bold)
                                    if (reached) Icon(Icons.Filled.Check, null, Modifier.size(16.dp))
                                    else Spacer(Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        if (editing) {
            ModalBottomSheet(
                onDismissRequest = { editing = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Box(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
                    WeeklyGoalEditor(state, count, busy) { date, goal ->
                        editing = false
                        save(date, goal)
                    }
                }
            }
        }
        if (info) {
            AlertDialog(
                onDismissRequest = { info = false },
                title = { Text(stringResource(R.string.streak_info)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (state.protectedLastWeek) Text(stringResource(R.string.streak_protected))
                        Text(stringResource(R.string.streak_rule))
                    }
                },
                confirmButton = {
                    TextButton({ info = false }) { Text(stringResource(R.string.streak_close)) }
                }
            )
        }
    }
}

@Composable
private fun WeeklyGoalEditor(
    state: WorkoutStreak,
    count: Int,
    busy: Boolean,
    save: (LocalDate, Int) -> Unit
) {
    var nextWeek by rememberSaveable(state.start) { mutableStateOf(false) }
    var draft by rememberSaveable(state.start, state.goal, state.nextGoal) { mutableStateOf<Int?>(null) }
    val original = if (nextWeek) state.nextGoal else state.goal
    val goal = draft ?: original
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.streak_goal), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            val less = stringResource(R.string.streak_goal_less)
            FilledTonalIconButton({ draft = goal - 1 }, Modifier.semantics { contentDescription = less },
                enabled = goal > 2 && !busy) {
                HorizontalDivider(Modifier.width(16.dp), thickness = 2.dp, color = LocalContentColor.current)
            }
            Text(stringResource(R.string.streak_day_count, goal), style = MaterialTheme.typography.titleLarge)
            FilledTonalIconButton({ draft = goal + 1 }, enabled = goal < 6 && !busy) {
                Icon(Icons.Filled.Add, stringResource(R.string.streak_goal_more))
            }
        }
        Text(stringResource(R.string.streak_effective), Modifier.fillMaxWidth())
        Column(Modifier.selectableGroup()) {
            for (next in listOf(false, true)) {
                val date = if (next) state.start.plusWeeks(1) else state.start
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                        selected = nextWeek == next, enabled = !busy, role = Role.RadioButton,
                        onClick = { nextWeek = next }
                    ), verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = nextWeek == next, onClick = null, enabled = !busy)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(if (next) R.string.streak_next_week else R.string.streak_now),
                        Modifier.weight(1f))
                    Text(date.format(format), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!nextWeek && goal != original) {
            val revoke = count >= state.goal && count < goal
            Text(
                if (revoke) stringResource(R.string.streak_revoke, goal)
                else stringResource(R.string.streak_recalculate),
                color = if (revoke) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.nextGoal != state.goal && state.nextGoal != goal) {
                Text(stringResource(R.string.streak_scheduled, state.nextGoal))
            }
        }
        Button(
            onClick = { save(if (nextWeek) state.start.plusWeeks(1) else state.start, goal) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            enabled = !busy && goal != original
        ) { Text(stringResource(R.string.streak_save)) }
    }
}

@Composable
private fun RowScope.Stat(label: String, value: String) {
    Text("$label  $value", Modifier.weight(1f), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun StreakMonth(state: WorkoutStreak, today: LocalDate) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(today).plusMonths(offset.toLong())
    val locale = LocalConfiguration.current.locales[0]
    Row(verticalAlignment = Alignment.CenterVertically) {
        val previous = stringResource(R.string.streak_previous)
        val next = stringResource(R.string.streak_next)
        IconButton({ offset-- }, Modifier.semantics { contentDescription = previous }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null) }
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
        IconButton({ offset++ }, Modifier.semantics { contentDescription = next }, enabled = offset < 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
    }
    Row {
        repeat(7) {
            Text(state.start.plusDays(it.toLong()).dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                Modifier.weight(1f), textAlign = TextAlign.Center)
        }
    }
    AnimatedContent(
        targetState = month,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            slideInHorizontally { it * direction } togetherWith slideOutHorizontally { -it * direction }
        },
        label = "Streak month"
    ) { visible ->
        val first = visible.atDay(1)
        val leading = (first.dayOfWeek.value - state.start.dayOfWeek.value + 7) % 7
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat((leading + visible.lengthOfMonth() + 6) / 7) { week ->
                Row {
                    repeat(7) { column ->
                        val date = first.plusDays((week * 7 + column - leading).toLong())
                        if (date.month == first.month) DayCell(date, date in state.days, date == today)
                        else Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun StreakCelebration(state: WorkoutStreak, close: () -> Unit) {
    Dialog(close) {
        Box {
            Surface(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Sparky(Modifier.size(120.dp), achieved = true)
                    Text(stringResource(R.string.streak_reached), style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(if (state.weeks in milestones && state.weeks == state.best)
                        stringResource(R.string.streak_milestone, state.weeks)
                        else pluralStringResource(R.plurals.streak_weeks, state.weeks, state.weeks),
                        color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    Row { repeat(7) {
                        val date = state.start.plusDays(it.toLong())
                        WeekMarker(date, date in state.days)
                    } }
                    Button(close, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.welcome_continue))
                    }
                }
            }
            Confetti(Modifier.matchParentSize())
        }
    }
}

@Composable
private fun Confetti(modifier: Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1500, easing = LinearEasing)) }
    val colors = MaterialTheme.colorScheme
    Canvas(modifier) {
        val t = progress.value
        if (t <= 0f || t >= 1f) return@Canvas
        repeat(32) { i ->
            val side = if (i % 2 == 0) -1 else 1
            val x = size.width * (.5f + side * (.16f + (i * 17 % 31) / 100f) * t)
            val y = size.height * (.26f - (.6f + i % 5 * .1f) * t + 1.38f * t * t)
            val point = Offset(x, y)
            rotate(i * 37f + t * 540f, point) {
                drawRect(if (i % 3 == 0) colors.onSurface else colors.primary,
                    point, Size(3.dp.toPx(), 7.dp.toPx()), alpha = 1f - t * t)
            }
        }
    }
}
