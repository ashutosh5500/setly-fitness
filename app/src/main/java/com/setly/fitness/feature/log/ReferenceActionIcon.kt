package com.setly.fitness.feature.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

/** Geometric controls keep their shape independent of the selected font. */
@Composable
internal fun ReferenceActionIcon(symbol: String, color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        when (symbol) {
            "+" -> {
                drawLine(color, Offset(w * .2f, h / 2), Offset(w * .8f, h / 2), stroke)
                drawLine(color, Offset(w / 2, h * .2f), Offset(w / 2, h * .8f), stroke)
            }
            "⋮" -> listOf(.25f, .5f, .75f).forEach {
                drawRect(color, Offset(w * .43f, h * it - stroke), androidx.compose.ui.geometry.Size(stroke * 2, stroke * 2))
            }
            else -> {
                drawLine(color, Offset(w * .65f, h * .22f), Offset(w * .35f, h * .5f), stroke, StrokeCap.Square)
                drawLine(color, Offset(w * .35f, h * .5f), Offset(w * .65f, h * .78f), stroke, StrokeCap.Square)
            }
        }
    }
}
