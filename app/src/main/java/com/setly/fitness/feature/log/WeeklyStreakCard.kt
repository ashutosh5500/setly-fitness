package com.setly.fitness.feature.log

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
import com.setly.fitness.domain.WorkoutStreak
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.weekFor
import com.setly.fitness.domain.withWeeklyGoal
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.delay

@Composable
internal fun rememberStreakToday(): LocalDate {
    val today by produceState(LocalDate.now()) {
        while (true) {
            val now = ZonedDateTime.now()
            value = now.toLocalDate()
            delay((value.plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli() -
                now.toInstant().toEpochMilli()).coerceIn(1000L, 60000L))
        }
    }
    return today
}

@Composable
internal fun WeeklyStreakCard(
    state: WorkoutStreak,
    today: LocalDate,
    selectedDate: LocalDate,
    settings: AppSettings,
    busy: Boolean,
    update: (AppSettings) -> Unit,
    candidate: String?,
    celebratedWeek: String?,
    consume: (String?) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val week = remember(state, selectedDate, settings.firstDayOfWeek, settings.streakGoals) {
        state.weekFor(selectedDate, settings)
    }
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
    var celebration by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(candidate, state, today) {
        if (candidate == null) return@LaunchedEffect
        if (candidate != today.toString()) {
            consume(null)
        } else if (today in state.days) {
            val earned = state.weekFor(today, settings).completed == state.goal &&
                celebratedWeek != state.start.toString()
            consume(if (earned) state.start.toString() else null)
            celebration = earned
        }
    }
    if (celebration) StreakCelebration(state) { celebration = false }
    val title = pluralStringResource(R.plurals.streak_weeks, state.weeks, state.weeks)
    Surface(
        onClick = { open = true },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        val achieved = week.completed >= week.goal
        val start = week.dates.first()
        val end = week.dates.last()
        val from = if (start.month == end.month) start.dayOfMonth.toString() else start.format(format)
        val subtitle = if (achieved) {
            stringResource(R.string.streak_trained, week.completed, from, end.format(format))
        } else {
            stringResource(R.string.streak_progress, week.completed, week.goal, from, end.format(format))
        }
        Column(
            Modifier.animateContentSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Sparky(Modifier.size(56.dp), achieved)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    androidx.compose.animation.AnimatedContent(
                        targetState = title,
                        transitionSpec = { slideInVertically { it } togetherWith slideOutVertically { -it } },
                        label = "Streak counter"
                    ) { value ->
                        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
            Row {
                week.dates.forEach { day ->
                    key(day) { WeekMarker(day, day in state.days) }
                }
            }
        }
    }
    if (open) {
        StreakDetails(state, today, busy, { open = false }) { effective, goal ->
            update(settings.withWeeklyGoal(effective, goal))
            open = false
        }
    }
}

@Composable
internal fun RowScope.WeekMarker(day: LocalDate, done: Boolean) {
    val locale = LocalConfiguration.current.locales[0]
    val label = day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale))
    val description = if (done) stringResource(R.string.streak_completed, label) else label
    val colors = MaterialTheme.colorScheme
    val amount by animateFloatAsState(
        if (done) 1f else 0f, spring(dampingRatio = .48f, stiffness = 400f), label = "Day check"
    )
    Column(
        Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            Modifier.size(24.dp).then(
                if (done) Modifier.background(colors.primary, CircleShape)
                else Modifier.border(2.dp, colors.outline, CircleShape)
            ), contentAlignment = Alignment.Center
        ) {
            if (done) Icon(Icons.Filled.Check, null, Modifier.size(18.dp).scale(amount), tint = colors.onPrimary)
        }
        Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).take(2),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun RowScope.DayCell(day: LocalDate, done: Boolean, today: Boolean) {
    val locale = LocalConfiguration.current.locales[0]
    val date = day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale))
    val label = if (today) stringResource(R.string.streak_today, date) else date
    val description = if (done) stringResource(R.string.streak_completed, label) else label
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Box(
        Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.sizeIn(minWidth = 32.dp, minHeight = 32.dp)
                .then(if (today) Modifier.border(2.dp, colors.primary, shape).padding(3.dp) else Modifier)
                .then(if (done) Modifier.background(colors.primary, shape) else Modifier)
                .padding(2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (done || today) FontWeight.Bold else FontWeight.Normal,
                color = if (done) colors.onPrimary else colors.onSurface)
        }
    }
}
