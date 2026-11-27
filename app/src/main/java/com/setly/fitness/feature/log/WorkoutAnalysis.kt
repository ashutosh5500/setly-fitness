package com.setly.fitness.feature.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.setly.fitness.domain.*
import com.setly.fitness.domain.settings.*
import java.time.LocalDate

private enum class AnalysisRange(val label: String, val days: Long?) {
    MONTH("Last 30 days", 30), QUARTER("Last 90 days", 90), YEAR("Last 365 days", 365), ALL("All time", null)
}

private val analysisMetrics = listOf(GraphMetric.WORKOUTS, GraphMetric.SETS, GraphMetric.WORKOUT_REPS, GraphMetric.WORKOUT_VOLUME)

@Composable
internal fun WorkoutAnalysis(model: WorkoutViewModel, exercises: List<Exercise>, units: UnitSystem, onOpenRepMax: () -> Unit) {
    var range by rememberSaveable { mutableStateOf(AnalysisRange.MONTH) }
    var grouping by rememberSaveable { mutableStateOf(GraphGrouping.WEEK) }
    var metric by rememberSaveable { mutableStateOf(GraphMetric.SETS) }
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(onClick = onOpenRepMax, modifier = Modifier.fillMaxWidth()) { Text("Rep-max grid") }
        AnalysisChoice("Period", range.label, AnalysisRange.entries.map { it to it.label }) { range = it }
        AnalysisChoice("Category", category ?: "All categories",
            listOf(null to "All categories") + categories.map { it to it }) {
            category = it
            exerciseId = null
        }
        AnalysisChoice("Exercise", candidates.find { it.id == exerciseId }?.name ?: "All exercises",
            listOf(null to "All exercises") + candidates.map { it.id to it.name }) { exerciseId = it }
        if (current == null) {
            CircularProgressIndicator()
        } else if (current.isEmpty()) {
            Text("No completed sets match these filters.", Modifier.padding(vertical = 16.dp))
        } else {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("Training totals", style = MaterialTheme.typography.titleMedium)
                    Text("${current.size} workout days · ${current.sumOf { it.sets }} sets · ${current.sumOf { it.reps }} reps")
                    Text("Volume: ${editableNumber(units.displayWeight(current.sumOf { it.volumeKg }))} ${units.graphUnit(GraphMetric.WORKOUT_VOLUME)}")
                }
            }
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
            }
        }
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
