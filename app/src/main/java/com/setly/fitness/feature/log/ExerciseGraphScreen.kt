package com.setly.fitness.feature.log

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseGraph
import com.setly.fitness.domain.ExercisePersonalRecord
import com.setly.fitness.domain.GraphGrouping
import com.setly.fitness.domain.GraphMetric
import com.setly.fitness.domain.GraphPoint
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.exerciseGraph
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.graphUnit
import com.setly.fitness.domain.settings.graphValue
import com.setly.fitness.domain.trendLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale
import kotlin.math.hypot

private enum class GraphPeriod(val label: String, val months: Long?) {
    ALL("All", null), MONTH("One Month", 1), THREE_MONTHS("Three Months", 3),
    SIX_MONTHS("Six Months", 6), YEAR("One Year", 12), CUSTOM("Custom Date", null)
}

@Composable
internal fun HistoryChart(exercise: Exercise, history: List<WorkoutSet>, units: UnitSystem = UnitSystem.METRIC) {
    val available = remember(exercise.type) { GraphMetric.entries.filter { it.supports(exercise.type) } }
    var metricName by rememberSaveable(exercise.id) { mutableStateOf(available.first().name) }
    var periodName by rememberSaveable(exercise.id) { mutableStateOf(GraphPeriod.ALL.name) }
    var groupingName by rememberSaveable(exercise.id) { mutableStateOf(GraphGrouping.WORKOUT.name) }
    var startText by rememberSaveable(exercise.id) { mutableStateOf(LocalDate.now().minusMonths(1).toString()) }
    var endText by rememberSaveable(exercise.id) { mutableStateOf(LocalDate.now().toString()) }
    var repsText by rememberSaveable(exercise.id) { mutableStateOf("") }
    var fromZero by rememberSaveable(exercise.id) { mutableStateOf(false) }
    var showPoints by rememberSaveable(exercise.id) { mutableStateOf(true) }
    var showTrend by rememberSaveable(exercise.id) { mutableStateOf(false) }
    val metric = GraphMetric.valueOf(metricName)
    val period = GraphPeriod.valueOf(periodName)
    val grouping = GraphGrouping.valueOf(groupingName)
    val start = if (period == GraphPeriod.CUSTOM) parseDate(startText) else period.months?.let { LocalDate.now().minusMonths(it) }
    val end = if (period == GraphPeriod.CUSTOM) parseDate(endText) else null
    val invalidDate = period == GraphPeriod.CUSTOM && (start == null || end == null || start.isAfter(end))
    val repCurves = metric == GraphMetric.WEIGHT_FOR_REPS || metric == GraphMetric.PERSONAL_RECORDS
    val repTokens = repsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val invalidReps = repCurves && repTokens.any { it.toIntOrNull()?.let { n -> n <= 0 } != false }
    val repCounts = if (repCurves) repTokens.mapNotNull { it.toIntOrNull() }.toSet() else emptySet()
    val graph by produceState<ExerciseGraph?>(null, exercise, history, metric, start, end, grouping, repsText, invalidDate) {
        value = null
        value = if (invalidDate || invalidReps) ExerciseGraph(emptyList()) else withContext(Dispatchers.Default) {
            exerciseGraph(exercise, history, metric, start, end, grouping, repCounts)
        }
    }

    GraphFavourites(exercise.id, GraphFavourite("", metricName, periodName, groupingName,
        startText, endText, repsText, fromZero, showPoints, showTrend), !invalidDate && !invalidReps) { favourite ->
        metricName = available.firstOrNull { it.name == favourite.metric }?.name ?: available.first().name
        periodName = GraphPeriod.entries.firstOrNull { it.name == favourite.period }?.name ?: GraphPeriod.ALL.name
        groupingName = GraphGrouping.entries.firstOrNull { it.name == favourite.grouping }?.name ?: GraphGrouping.WORKOUT.name
        startText = favourite.from
        endText = favourite.to
        repsText = favourite.reps
        fromZero = favourite.axisZero
        showPoints = favourite.points
        showTrend = favourite.trend
    }
    GraphChoice("Graph", metric.title, available.map { it.title }) { title ->
        metricName = available.first { it.title == title }.name
    }
    GraphChoice("Date", period.label, GraphPeriod.entries.map { it.label }) { title ->
        periodName = GraphPeriod.entries.first { it.label == title }.name
    }
    if (period == GraphPeriod.CUSTOM) {
        OutlinedTextField(startText, { startText = it }, singleLine = true,
            label = { Text("Start date (YYYY-MM-DD)") }, isError = invalidDate, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(endText, { endText = it }, singleLine = true,
            label = { Text("End date (YYYY-MM-DD)") }, isError = invalidDate, modifier = Modifier.fillMaxWidth())
        if (invalidDate) Text("Enter valid dates; start must not be after end.", color = MaterialTheme.colorScheme.error)
    }
    if (repCurves) {
        OutlinedTextField(repsText, { repsText = it }, singleLine = true,
            label = { Text("Rep counts (for example 5,8,10)") }, supportingText = { Text("Leave empty for all rep counts") },
            isError = invalidReps, modifier = Modifier.fillMaxWidth())
    } else {
        GraphChoice("Group", grouping.title, GraphGrouping.entries.map { it.title }) { title ->
            groupingName = GraphGrouping.entries.first { it.title == title }.name
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FilterChip(fromZero, { fromZero = !fromZero }, label = { Text("Axis from 0") })
        FilterChip(showPoints, { showPoints = !showPoints }, label = { Text("Points") })
        FilterChip(showTrend, { showTrend = !showTrend }, label = { Text("Trend") })
    }
    val currentGraph = remember(graph, units, metric) {
        graph?.let { source -> ExerciseGraph(source.series.map { series ->
            series.copy(points = series.points.map { it.copy(value = units.graphValue(metric, it.value)) })
        }) }
    }
    when {
        invalidDate || invalidReps -> Unit
        currentGraph == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        currentGraph.points.isEmpty() -> Text("No records found for the selected time period", Modifier.padding(vertical = 24.dp))
        else -> {
            SharedTrainingChart("${exercise.name} · ${metric.title}") {
                Text(units.graphUnit(metric), style = MaterialTheme.typography.labelMedium)
                GraphPlot(currentGraph, metric, units.graphUnit(metric), fromZero, showPoints, showTrend)
                Text("Completed sets only", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
internal fun RecentExerciseProgress(
    exercise: Exercise, history: List<WorkoutSet>, units: UnitSystem,
    personalRecords: List<ExercisePersonalRecord>
) {
    val metric = GraphMetric.entries.first { it.supports(exercise.type) }
    val recent by produceState<ExerciseGraph?>(null, exercise, history, units, metric) {
        value = withContext(Dispatchers.Default) {
            val full = exerciseGraph(exercise, history, metric)
            val dates = full.points.map { it.date }.distinct().sorted().takeLast(6).toSet()
            ExerciseGraph(full.series.map { series ->
                series.copy(points = series.points.filter { it.date in dates }.map {
                    it.copy(value = units.graphValue(metric, it.value))
                })
            })
        }
    }
    val graph = recent
    val unit = if (metric == GraphMetric.MAX_WEIGHT) LogField.WEIGHT.columnTitle(units) else units.graphUnit(metric)
    val recordMarks = remember(personalRecords, graph, metric, units) {
        if (metric != GraphMetric.MAX_WEIGHT) emptySet() else {
            val bestSets = personalRecords.filter { it.actualBest }
                .mapNotNull { record -> record.set.weightKg?.let { record.set.date to units.displayWeight(it) } }
                .toSet()
            graph?.points.orEmpty().filter { it.date to it.value in bestSets }.map { it.date }.toSet()
        }
    }
    when {
        graph == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        graph.points.isEmpty() -> Text(stringResource(R.string.detail_no_chart_data))
        else -> SharedTrainingChart(if (metric == GraphMetric.MAX_WEIGHT) stringResource(R.string.detail_heaviest_set) else metric.title) {
            Text("${formatValue(graph.points.maxOf { it.value })} $unit",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineLarge)
            Text("${metric.title} ($unit)")
            GraphPlot(graph, metric, unit, false, true, false, recordMarks, overview = true)
            if (recordMarks.isNotEmpty()) Text(stringResource(R.string.detail_record_marker),
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun GraphChoice(label: String, value: String, choices: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text("$label: $value  ▾") }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(choice) }, onClick = { onSelect(choice); expanded = false })
            }
        }
    }
    HorizontalDivider()
}

@Composable
internal fun GraphPlot(graph: ExerciseGraph, metric: GraphMetric, unit: String, fromZero: Boolean, showPoints: Boolean, showTrend: Boolean, recordDates: Set<LocalDate> = emptySet(), overview: Boolean = false) {
    val palette = listOf(MaterialTheme.colorScheme.primary, Color(0xFFEF6C00), Color(0xFF43A047),
        Color(0xFFAB47BC), Color(0xFFEF5350), Color(0xFF26A69A), Color(0xFF8D6E63), Color(0xFF78909C))
    val trends = remember(graph, showTrend) { if (showTrend) graph.series.map { trendLine(it.points) } else emptyList() }
    val data = graph.points
    val allValues = data.map { it.value } + trends.flatten().map { it.value }
    val firstDay = data.minOf { it.date }.toEpochDay()
    val lastDay = data.maxOf { it.date }.toEpochDay()
    val days = (lastDay - firstDay).coerceAtLeast(1)
    val lowest = if (fromZero) 0.0 else allValues.min()
    val highest = allValues.max()
    val bottom = if (highest == lowest && !fromZero) lowest - maxOf(1.0, kotlin.math.abs(lowest) * .1) else lowest
    val top = if (highest == bottom) bottom + 1.0 else highest
    var selection by rememberSaveable(graph) { mutableStateOf<String?>(null) }
    val selected = graph.series.flatMap { series -> series.points.map { series.label to it } }
        .find { (label, point) -> "$label|${point.date}" == selection }
    val density = LocalDensity.current
    val left = with(density) { 48.dp.toPx() }
    val right = with(density) { 12.dp.toPx() }
    val upper = with(density) { 12.dp.toPx() }
    val lower = with(density) { 32.dp.toPx() }
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val paint = remember(textColor, density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; textSize = with(density) { 10.sp.toPx() } }
    }
    val foreground = MaterialTheme.colorScheme.onSurface
    val grid = foreground.copy(alpha = .18f)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(260.dp)
            .semantics {
                contentDescription = metric.title + ", " + graph.series.joinToString { series ->
                    series.label + ": " + series.points.take(20)
                        .joinToString { "${it.date} ${formatValue(it.value)}" }
                }
            }
            .pointerInput(graph, bottom, top) {
                detectTapGestures { tap ->
                    val width = (size.width - left - right).coerceAtLeast(1f)
                    val height = (size.height - upper - lower).coerceAtLeast(1f)
                    val nearest = graph.series.flatMap { series ->
                        series.points.map { point ->
                            val x =
                                left + (point.date.toEpochDay() - firstDay).toFloat() / days * width
                            val y =
                                upper + (1 - (point.value - bottom) / (top - bottom)).toFloat() * height
                            Triple(series.label, point, hypot(tap.x - x, tap.y - y))
                        }
                    }.minByOrNull { it.third }
                    selection = nearest?.let { "${it.first}|${it.second.date}" }
                }
            }) {
        val width = (size.width - left - right).coerceAtLeast(1f)
        val height = (size.height - upper - lower).coerceAtLeast(1f)
        fun position(point: GraphPoint) = Offset(
            left + (point.date.toEpochDay() - firstDay).toFloat() / days * width,
            upper + (1 - (point.value - bottom) / (top - bottom)).toFloat() * height)
        repeat(5) { index ->
            val y = upper + height * index / 4
            drawLine(grid, Offset(left, y), Offset(left + width, y))
            drawContext.canvas.nativeCanvas.drawText(formatValue(top - (top - bottom) * index / 4), 0f, y + 4.dp.toPx(), paint)
        }
        graph.series.forEachIndexed { index, series ->
            val color = if (overview) foreground else palette[index % palette.size]
            val offsets = series.points.map(::position)
            offsets.zipWithNext().forEach { (a, b) -> drawLine(color, a, b, 2.dp.toPx()) }
            if (showPoints || offsets.size == 1) offsets.forEach { drawCircle(color, 3.dp.toPx(), it) }
            series.points.forEachIndexed { pointIndex, point ->
                if (point.date in recordDates) drawCircle(palette.first(), 6.dp.toPx(), offsets[pointIndex])
            }
            if (showTrend) trends[index].map(::position).zipWithNext().forEach { (a, b) ->
                drawLine(color.copy(alpha = .65f), a, b, 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
        }
        selected?.let { (_, point) -> drawCircle(palette.first(), 6.dp.toPx(), position(point), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
        drawContext.canvas.nativeCanvas.drawText(LocalDate.ofEpochDay(firstDay).toString(), left, size.height - 4.dp.toPx(), paint)
        val last = LocalDate.ofEpochDay(lastDay).toString()
        if (lastDay != firstDay) drawContext.canvas.nativeCanvas.drawText(last, left + width - paint.measureText(last), size.height - 4.dp.toPx(), paint)
    }
    selected?.let { (label, point) ->
        Text("${point.date} · $label · ${formatValue(point.value)} ${unit}", modifier = Modifier.padding(vertical = 8.dp))
    }
    graph.series.forEachIndexed { index, series ->
        Text("●  ${series.label}", color = palette[index % palette.size], style = MaterialTheme.typography.labelMedium)
    }
}

private fun parseDate(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim()) }.getOrNull()
private fun formatValue(value: Double): String = String.format(Locale.getDefault(), "%.1f", value)
