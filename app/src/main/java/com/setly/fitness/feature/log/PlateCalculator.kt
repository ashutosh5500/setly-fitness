package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
internal fun PlateCalculatorDialog(units: UnitSystem, enteredWeight: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Plate calculator", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                PlateCalculator(units, enteredWeight)
            }
        }
    }
}

@Composable
private fun PlateCalculator(units: UnitSystem, enteredWeight: String) {
    val metric = units == UnitSystem.METRIC
    val unit = if (metric) "kg" else "lb"
    val weights = remember(units) {
        if (metric) listOf(2500, 2000, 1500, 1000, 500, 250, 125)
        else listOf(4500, 3500, 2500, 1000, 500, 250, 125)
    }
    var barInput by rememberSaveable(units) { mutableStateOf(if (metric) "20" else "45") }
    var targetInput by rememberSaveable(units) {
        mutableStateOf(parseLoad(enteredWeight)?.takeIf { it > 0 }?.let(::formatPlateWeight).orEmpty())
    }
    var inventory by rememberSaveable(units) { mutableStateOf(IntArray(weights.size) { 2 }) }
    val target = parseLoad(targetInput)
    val bar = parseLoad(barInput)
    val valid = target != null && target > 0 && bar != null && bar <= target
    val inputs = remember(weights, inventory) { weights.mapIndexed { index, weight -> PlateStock(weight, inventory[index]) } }
    val result by key(target, bar, inputs) {
        produceState<PlateLoad?>(null) {
            if (valid && target != null && bar != null) {
                value = withContext(Dispatchers.Default) { calculatePlateLoad(target, bar, inputs) }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(barInput, { barInput = it }, label = { Text("Bar weight ($unit)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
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
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${formatPlateWeight(load.total)} $unit total", style = MaterialTheme.typography.headlineSmall)
                        if (load.total != target) Text("Closest available load below the target")
                        BarbellPreview(load.perSide)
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
        weights.forEachIndexed { index, weight ->
            val count = inventory[index]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${formatPlateWeight(weight)} $unit", Modifier.weight(1f))
                TextButton(enabled = count > 0, onClick = {
                    inventory = inventory.copyOf().apply { this[index] = count - 1 }
                }) { Text("−") }
                Text(count.toString())
                TextButton(enabled = count < MAX_PLATE_PAIRS, onClick = {
                    inventory = inventory.copyOf().apply { this[index] = count + 1 }
                }) { Text("+") }
            }
        }
    }
}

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
    Canvas(Modifier.fillMaxWidth().height(88.dp)) {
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
