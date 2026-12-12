package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import com.setly.fitness.R
import com.setly.fitness.domain.MAX_BAR_LOAD
import com.setly.fitness.domain.MAX_PLATE_PAIRS
import com.setly.fitness.domain.PlateLoad
import com.setly.fitness.domain.PlateStock
import com.setly.fitness.domain.calculatePlateLoad
import com.setly.fitness.domain.settings.UnitSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal

@Composable
internal fun PlateCalculatorDialog(units: UnitSystem, enteredWeight: String, exerciseId: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding()
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.navigate_up)) }
                    Text(stringResource(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
                Box(Modifier.weight(1f)) { PlateCalculator(units, enteredWeight, exerciseId) }
                Button(
                    onDismiss, Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 8.dp)
                        .heightIn(min = 56.dp),
                    shape = MaterialTheme.shapes.large) { Text(stringResource(R.string.more_back_workout)) }
            }
        }
    }
}

@Composable
private fun PlateCalculator(units: UnitSystem, enteredWeight: String, exerciseId: String) {
    val metric = units == UnitSystem.METRIC
    val unit = if (metric) "kg" else "lb"
    val defaultWeights = remember(units) {
        if (metric) listOf(2500, 2000, 1500, 1000, 500, 250, 125)
        else listOf(4500, 3500, 2500, 1000, 500, 250, 125)
    }
    val defaultStock = remember(defaultWeights) { defaultWeights.map { PlateStock(it, 2) } }
    val app = LocalContext.current.applicationContext
    val storage = remember(app) { app.getSharedPreferences("plate_calculator", android.content.Context.MODE_PRIVATE) }
    val stockKey = "stock.${units.name}"
    val barKey = "bar.${units.name}.$exerciseId"
    val defaultBar = if (metric) "20" else "45"
    var savedBar by rememberSaveable(units, exerciseId) { mutableStateOf(storage.getString(barKey, defaultBar) ?: defaultBar) }
    var barInput by rememberSaveable(units, exerciseId) { mutableStateOf(savedBar) }
    var targetInput by rememberSaveable(units) {
        mutableStateOf(parseLoad(enteredWeight)?.takeIf { it > 0 }?.let(::formatPlateWeight).orEmpty())
    }
    var storedStock by rememberSaveable(units) {
        mutableStateOf(storage.getString(stockKey, null) ?: encodeStock(defaultStock))
    }
    fun saveStock(stock: List<PlateStock>) {
        storedStock = encodeStock(stock)
        storage.edit { putString(stockKey, storedStock) }
    }
    var customInput by rememberSaveable(units) { mutableStateOf("") }
    var showBarbell by rememberSaveable { mutableStateOf(true) }
    val target = parseLoad(targetInput)
    val bar = parseLoad(barInput)
    val valid = target != null && target > 0 && bar != null && bar <= target
    val inputs = remember(storedStock, defaultStock) { decodeStock(storedStock).ifEmpty { defaultStock } }
    val customWeight = parseLoad(customInput)?.takeIf { weight -> weight > 0 && inputs.none { it.weight == weight } }
    val result by key(target, bar, inputs) {
        produceState<PlateLoad?>(null) {
            if (valid && target != null && bar != null) {
                value = withContext(Dispatchers.Default) { calculatePlateLoad(target, bar, inputs) }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.workout_plate_calculator), style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold)
        OutlinedTextField(barInput, { barInput = it }, label = { Text("Bar weight ($unit)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        if (bar != null && barInput != savedBar) TextButton(onClick = {
            savedBar = formatPlateWeight(bar)
            barInput = savedBar
            storage.edit { putString(barKey, savedBar) }
        }) { Text(if (exerciseId.isEmpty()) stringResource(R.string.plate_save_bar) else "Save bar for this exercise") }
        OutlinedTextField(targetInput, { targetInput = it }, label = { Text("Target weight ($unit)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        if (!valid) {
            val message = if (target != null && bar != null && target < bar) "The target is lighter than the bar."
            else if (targetInput.isBlank()) "Enter a target weight to see the plate layout."
            else "Enter weights up to 2,000 $unit with at most two decimal places."
            Text(message, color = MaterialTheme.colorScheme.error)
        } else {
            val load = result
            if (load == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(stringResource(R.string.plate_load_title), style = MaterialTheme.typography.labelLarge)
                        Text("${formatPlateWeight(load.total)} $unit", style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.plate_bar_summary, formatPlateWeight(requireNotNull(bar)), unit,
                            formatPlateWeight((load.total - bar) / 2)))
                        if (load.total != target) Text("Closest available load below the target")
                        TextButton(onClick = { showBarbell = !showBarbell }) {
                            Text(if (showBarbell) "Hide bar preview" else "Show bar preview")
                        }
                        if (showBarbell) BarbellPreview(load.perSide)
                        Text("Load on each side", style = MaterialTheme.typography.titleMedium)
                        if (load.perSide.isEmpty()) Text("No plates needed for this load.")
                        load.perSide.forEach { plate ->
                            Text("${plate.pairs} × ${formatPlateWeight(plate.weight)} $unit")
                        }
                    }
                }
            }
        }
        Text("Available plate pairs", style = MaterialTheme.typography.titleMedium)
        Text("One pair adds one plate to each side.", style = MaterialTheme.typography.bodySmall)
        inputs.forEach { plate ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${formatPlateWeight(plate.weight)} $unit", Modifier.weight(1f))
                TextButton(enabled = plate.pairs > 0, onClick = {
                    saveStock(inputs.map { if (it == plate) it.copy(pairs = it.pairs - 1) else it })
                }) { Text("−") }
                Text(plate.pairs.toString())
                TextButton(enabled = plate.pairs < MAX_PLATE_PAIRS, onClick = {
                    saveStock(inputs.map { if (it == plate) it.copy(pairs = it.pairs + 1) else it })
                }) { Text("+") }
                if (plate.weight !in defaultWeights) {
                    TextButton(onClick = { saveStock(inputs - plate) }) { Text("Remove") }
                }
            }
        }
        if (inputs.size < 24) {
            OutlinedTextField(customInput, { customInput = it }, label = { Text("Custom plate weight ($unit)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            TextButton(enabled = customWeight != null, onClick = {
                customWeight?.let { saveStock((inputs + PlateStock(it, 1)).sortedByDescending(PlateStock::weight)) }
                customInput = ""
            }) { Text("Add plate") }
        }
        TextButton(onClick = {
            savedBar = defaultBar
            barInput = defaultBar
            saveStock(defaultStock)
            storage.edit { remove(barKey) }
        }) { Text("Reset bar and plates") }
    }
}

private fun encodeStock(stock: List<PlateStock>): String = stock.joinToString(",") { "${it.weight}:${it.pairs}" }

private fun decodeStock(raw: String): List<PlateStock> = raw.split(',').mapNotNull { row ->
    val values = row.split(':')
    val weight = values.firstOrNull()?.toIntOrNull()?.takeIf { it in 1..MAX_BAR_LOAD }
    val pairs = values.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..MAX_PLATE_PAIRS }
    if (weight != null && pairs != null) PlateStock(weight, pairs) else null
}.distinctBy { it.weight }.take(24)

private fun parseLoad(input: String): Int? {
    val normalized = input.trim().replace(',', '.')
    if (normalized.length > 8 || !normalized.matches(Regex("[0-9]+(?:\\.[0-9]{0,2})?"))) return null
    return normalized.toBigDecimalOrNull()?.movePointRight(2)?.toLong()?.takeIf { it in 0L..MAX_BAR_LOAD.toLong() }?.toInt()
}

private fun formatPlateWeight(value: Int): String =
    BigDecimal.valueOf(value.toLong(), 2).stripTrailingZeros().toPlainString()


@Composable
private fun BarbellPreview(perSide: List<PlateStock>) {
    val shaft = MaterialTheme.colorScheme.onPrimaryContainer
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary
    )
    val count = perSide.sumOf { it.pairs }
    val largest = perSide.maxOfOrNull { it.weight } ?: 1
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(88.dp)
    ) {
        val centerY = size.height / 2f
        val inset = size.width * 0.06f
        drawLine(shaft, Offset(inset, centerY), Offset(size.width - inset, centerY), strokeWidth = 4.dp.toPx())
        val spacing = if (count == 0) 0f else minOf(18.dp.toPx(), size.width * 0.29f / count)
        val plateWidth = spacing * 0.8f
        var index = 0
        perSide.forEachIndexed { group, stock ->
            val height = size.height * (0.32f + 0.58f * stock.weight.toFloat() / largest)
            repeat(stock.pairs) {
                val right = size.width * 0.66f + spacing * index++
                for (x in listOf(right, size.width - right - plateWidth)) {
                    drawRoundRect(
                        color = palette[group % palette.size],
                        topLeft = Offset(x, centerY - height / 2f),
                        size = Size(plateWidth, height),
                        cornerRadius = CornerRadius(plateWidth * 0.22f)
                    )
                }
            }
        }
    }
}
