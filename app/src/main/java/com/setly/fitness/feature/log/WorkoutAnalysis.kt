package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.R
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseGraph
import com.setly.fitness.domain.GraphGrouping
import com.setly.fitness.domain.GraphMetric
import com.setly.fitness.domain.GraphSeries
import com.setly.fitness.domain.TrainingBreakdown
import com.setly.fitness.domain.exerciseGraph
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.graphUnit
import com.setly.fitness.domain.settings.graphValue
import com.setly.fitness.domain.trainingGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class AnalysisRange(val label: String, val days: Long?) {
    MONTH("Last 30 days", 30), QUARTER("Last 90 days", 90), YEAR("Last 365 days", 365), ALL("All time", null)
}

private enum class AnalysisView { TOTALS, BREAKDOWN, COMPARE }

private val analysisMetrics = listOf(GraphMetric.WORKOUTS, GraphMetric.SETS, GraphMetric.WORKOUT_REPS,
    GraphMetric.WORKOUT_VOLUME, GraphMetric.WORKOUT_TIME)

@Composable
internal fun WorkoutAnalysis(model: WorkoutViewModel, exercises: List<Exercise>, units: UnitSystem, onOpenWorkout: () -> Unit, onOpenRepMax: () -> Unit) {
    var range by rememberSaveable { mutableStateOf(AnalysisRange.MONTH) }
    var grouping by rememberSaveable { mutableStateOf(GraphGrouping.WEEK) }
    var metric by rememberSaveable { mutableStateOf(GraphMetric.SETS) }
    var view by rememberSaveable { mutableStateOf(AnalysisView.TOTALS) }
    var byExercise by rememberSaveable { mutableStateOf(false) }
    var breakdownMetric by rememberSaveable { mutableStateOf(GraphMetric.SETS) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    val categories = remember(exercises) { exercises.map { it.category }.distinct().sorted() }
    val candidates = remember(exercises, category) { exercises.filter { category == null || it.category == category } }
    val today = LocalDate.now()
    val start = range.days?.let { today.minusDays(it - 1) }
    val source = remember(model, start, today, category, exerciseId) {
        model.trainingTotals(start, today, category, exerciseId)
    }
    val totals by key(source) { source.collectAsStateWithLifecycle(initialValue = null) }
    val current = totals
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp)
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.analysis_heading), style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold)
            if (view == AnalysisView.TOTALS && current != null && current.isNotEmpty()) {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(stringResource(R.string.analysis_total_volume), style = MaterialTheme.typography.labelLarge)
                        Text("${editableNumber(units.displayWeight(current.sumOf { it.volumeKg }))} ${units.graphUnit(GraphMetric.WORKOUT_VOLUME)}",
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.displaySmall)
                        Text("${current.size} workout days · ${current.sumOf { it.sets }} sets · ${current.sumOf { it.reps }} reps")
                    }
                }
            }
            OutlinedButton(onClick = onOpenRepMax, modifier = Modifier.fillMaxWidth()) { Text("Rep-max grid") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(view == AnalysisView.TOTALS, { view = AnalysisView.TOTALS }, label = { Text("Totals") })
                FilterChip(view == AnalysisView.BREAKDOWN, { view = AnalysisView.BREAKDOWN }, label = { Text("Breakdown") })
                FilterChip(view == AnalysisView.COMPARE, { view = AnalysisView.COMPARE }, label = { Text("Compare") })
            }
            AnalysisChoice("Period", range.label, AnalysisRange.entries.map { it to it.label }) { range = it }
            if (view == AnalysisView.COMPARE) {
                ExerciseComparisonChart(model, exercises, units, start, today)
                return@Column
            }
            AnalysisChoice("Category", category ?: "All categories",
                listOf(null to "All categories") + categories.map { it to it }) {
                category = it
                exerciseId = null
            }
            AnalysisExerciseChoice("Exercise", candidates.find { it.id == exerciseId }?.name ?: "All exercises",
                listOf(null to "All exercises") + candidates.map { it.id to it.name }) { exerciseId = it }
            if (view == AnalysisView.BREAKDOWN) {
                AnalysisChoice("Break down by", if (byExercise) "Exercises" else "Categories",
                    listOf(false to "Categories", true to "Exercises")) { byExercise = it }
                AnalysisChoice("Measure", breakdownMetric.title,
                    analysisMetrics.filterNot { it == GraphMetric.WORKOUT_TIME }.map { it to it.title }) {
                    breakdownMetric = it
                }
                val breakdown = remember(model, start, today, category, exerciseId, byExercise) {
                    model.trainingBreakdown(start, today, category, exerciseId, byExercise)
                }
                val rows by key(breakdown) { breakdown.collectAsStateWithLifecycle(initialValue = null) }
                val values = rows
                if (values == null) CircularProgressIndicator()
                else if (values.isEmpty()) Text("No completed sets match these filters.")
                else TrainingBreakdownRows(values, breakdownMetric, units)
            } else if (current == null) {
                CircularProgressIndicator()
            } else if (current.isEmpty()) {
                Text("No completed sets match these filters.", Modifier.padding(vertical = 16.dp))
            } else {
                AnalysisChoice("Chart", metric.title, analysisMetrics.map { it to it.title }) { metric = it }
                AnalysisChoice("Group by", grouping.title, GraphGrouping.entries.map { it to it.title }) { grouping = it }
                val graph = remember(current, metric, grouping, units) {
                    val raw = trainingGraph(current, metric, grouping)
                    ExerciseGraph(raw.series.map { series ->
                        series.copy(points = series.points.map { it.copy(value = units.graphValue(metric, it.value)) }
                            .filter { it.value.isFinite() })
                    }.filter { it.points.isNotEmpty() })
                }
                if (graph.points.isNotEmpty()) {
                    GraphPlot(graph, metric, units.graphUnit(metric), fromZero = true, showPoints = true, showTrend = false)
                } else if (metric == GraphMetric.WORKOUT_TIME) {
                    Text("No finished workout times match these filters.")
                }
            }
        }
        Button(
            onOpenWorkout, Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .heightIn(min = 56.dp),
            shape = MaterialTheme.shapes.large) {
            Text(stringResource(R.string.analysis_view_workout), Modifier.weight(1f))
            Text("→")
        }
    }
}

@Composable
private fun ExerciseComparisonChart(model: WorkoutViewModel, exercises: List<Exercise>, units: UnitSystem,
    start: LocalDate?, end: LocalDate) {
    var ids by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var selectedMetric by rememberSaveable { mutableStateOf(GraphMetric.MAX_WEIGHT) }
    var grouping by rememberSaveable { mutableStateOf(GraphGrouping.WORKOUT) }
    val chosen = ids.mapNotNull { id -> exercises.firstOrNull { it.id == id } }
    val available = exercises.filterNot { it.archived || it.id in ids }.sortedBy { it.name }
    if (chosen.size < 5 && available.isNotEmpty()) AnalysisExerciseChoice(
        "Add exercise", "Choose", available.map { it.id to it.name }
    ) { ids = ArrayList(ids + it) }
    for (exercise in chosen) Row(Modifier.fillMaxWidth()) {
        Text(
            exercise.name, Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
        )
        TextButton(onClick = { ids = ArrayList(ids - exercise.id) }) { Text("Remove") }
    }
    if (chosen.size < 2) {
        Text("Select at least two exercises to compare.")
        return
    }
    val options = GraphMetric.entries.filter { metric ->
        metric !in setOf(GraphMetric.WEIGHT_FOR_REPS, GraphMetric.PERSONAL_RECORDS) &&
            chosen.all { metric.supports(it.type) }
    }
    val metric = selectedMetric.takeIf { it in options } ?: options.first()
    AnalysisChoice("Chart", metric.title, options.map { it to it.title }) { selectedMetric = it }
    AnalysisChoice("Group by", grouping.title, GraphGrouping.entries.map { it to it.title }) { grouping = it }
    val source = remember(model, chosen) { model.comparisonHistory(chosen.map { it.id }) }
    val history by key(source) { source.collectAsStateWithLifecycle(initialValue = null) }
    val graph by produceState<ExerciseGraph?>(null, history, chosen, metric, start, end, grouping, units) {
        value = history?.let { rows ->
            withContext(Dispatchers.Default) {
                val byExercise = rows.groupBy { it.exerciseId }
                ExerciseGraph(chosen.flatMap { exercise ->
                    exerciseGraph(exercise, byExercise[exercise.id].orEmpty(), metric, start, end, grouping).series
                        .map { series -> GraphSeries(exercise.name,
                            series.points.map { point -> point.copy(value = units.graphValue(metric, point.value)) }) }
                })
            }
        }
    }
    val current = graph
    if (current == null) CircularProgressIndicator()
    else if (current.points.isEmpty()) Text("No completed sets match these filters.")
    else SharedTrainingChart("Exercise comparison · ${metric.title}") {
        GraphPlot(current, metric, units.graphUnit(metric), fromZero = true, showPoints = true, showTrend = false)
    }
}

@Composable
private fun TrainingBreakdownRows(rows: List<TrainingBreakdown>, metric: GraphMetric, units: UnitSystem) {
    val ordered = rows.sortedByDescending { it.value(metric) }
    val max = ordered.first().value(metric)
    for (row in ordered) {
        val value = row.value(metric)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(row.label, Modifier.weight(1f))
                Text("${editableNumber(units.graphValue(metric, value))} ${units.graphUnit(metric)}")
            }
            LinearProgressIndicator(
                progress = { if (max > 0) (value / max).toFloat().coerceIn(0f, 1f) else 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun <T> AnalysisExerciseChoice(label: String, value: String, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("$label: $value") }
    if (open) {
        var query by rememberSaveable { mutableStateOf("") }
        val matches = remember(options, query) {
            options.filter { it.second.contains(query.trim(), ignoreCase = true) }
                .sortedWith(compareBy<Pair<T, String>> { it.first != null }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.second })
        }
        AlertDialog(onDismissRequest = { open = false }, title = { Text(label) }, text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Search exercises") })
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(matches) { (id, title) ->
                        DropdownMenuItem(text = { Text(title) }, onClick = { open = false; onSelect(id) })
                    }
                    if (matches.isEmpty()) item { Text("No matching exercises", Modifier.padding(12.dp)) }
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } })
    }
}

@Composable
private fun <T> AnalysisChoice(label: String, value: String, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text("$label: $value") }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 320.dp)) {
            options.forEach { (option, title) ->
                DropdownMenuItem(text = { Text(title) }, onClick = {
                    expanded = false
                    onSelect(option)
                })
            }
        }
    }
}
