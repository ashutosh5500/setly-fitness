package com.setly.fitness.feature.log

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal const val FEEDBACK_MS = 160

/** Animate incoming content only, so the previous destination cannot receive input. */
@Composable
internal fun <T> Modifier.contentEntrance(
    target: T, duration: Int = 140, direction: (T, T) -> Int = { _, _ -> 0 }
): Modifier {
    var previous by remember { mutableStateOf(target) }
    var travel by remember { mutableIntStateOf(0) }
    // The new content must start at its entrance position on the very first frame.
    val progress = remember(target) { Animatable(if (previous == target) 1f else 0f) }
    val distance = with(LocalDensity.current) { 24.dp.toPx() } *
        if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    LaunchedEffect(target) {
        if (previous != target) {
            travel = direction(previous, target).coerceIn(-1, 1)
            previous = target
            progress.animateTo(1f, tween(if (travel == 0) 140 else duration))
        }
    }
    return graphicsLayer {
        alpha = progress.value
        translationX = distance * travel * (1f - progress.value)
    }
}

/** Retain only pixels during a date query. The loading branch owns no workout actions. */
@Composable
internal fun Modifier.holdDayWhileLoading(ready: Boolean): Modifier {
    val layer = rememberGraphicsLayer()
    return drawWithContent {
        if (ready) layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }
}
