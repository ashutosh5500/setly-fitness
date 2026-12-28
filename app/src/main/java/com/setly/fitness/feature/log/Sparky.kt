package com.setly.fitness.feature.log

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import kotlinx.coroutines.delay

// Illustration palette stays consistent on both light and dark surfaces.
private val orange = Color(0xFFFF6B0A)
private val amber = Color(0xFFFFBD19)
private val ink = Color(0xFF321807)
private val band = Color(0xFFD4FA36)

@Composable
internal fun Sparky(modifier: Modifier, achieved: Boolean) {
    val blink = remember { Animatable(0f) }
    val cheer = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5200)
            blink.animateTo(1f, tween(100))
            blink.animateTo(0f, tween(150))
        }
    }
    LaunchedEffect(achieved) {
        if (achieved) {
            cheer.animateTo(1f, tween(210))
            cheer.animateTo(0f, tween(380))
        } else cheer.snapTo(0f)
    }
    Canvas(modifier) {
        scale(size.minDimension / 100f, pivot = Offset.Zero) {
            val lift = cheer.value
            val tip = 53f + 6f * blink.value - 6f * lift
            for (side in listOf(-1f, 1f)) {
                val fist = Offset(50 + side * 42, 51f - (if (achieved) 7 else 0) - 8 * lift)
                val elbow = Offset(50 + side * 39, 67f - 4 * lift)
                drawLine(orange, Offset(50 + side * 26, 73f), elbow, 7f, StrokeCap.Round)
                drawLine(orange, elbow, fist, 7f, StrokeCap.Round)
                drawCircle(orange, 7f, fist)
                drawCircle(amber, 2.8f, fist + Offset(-side * 3, -1f))
            }
            drawPath(Path().apply {
                moveTo(tip, 2f)
                cubicTo(71f, 20f, 16f, 31f, 16f, 63f)
                cubicTo(16f, 106f, 81f, 111f, 84f, 64f)
                cubicTo(86f, 34f, 78f, 12f, tip, 2f)
            }, orange)
            drawPath(Path().apply {
                moveTo(69f, 24f)
                cubicTo(68f, 43f, 25f, 40f, 24f, 67f)
                cubicTo(24f, 78f, 32f, 83f, 39f, 86f)
                lineTo(36f, 77f)
                quadraticTo(42f, 87f, 54f, 91f)
                quadraticTo(55f, 83f, 68f, 78f)
                lineTo(64f, 85f)
                cubicTo(88f, 71f, 67f, 49f, 69f, 24f)
            }, amber)
            drawPath(Path().apply {
                moveTo(15f, 54f)
                quadraticTo(40f, 36f, 86f, 54f)
                lineTo(85f, 43f)
                quadraticTo(48f, 25f, 20f, 41f)
                close()
            }, band)
            for (x in listOf(37f, 64f)) {
                val eye = Offset(x, 60f)
                scale(1f, 1.35f - blink.value * 1.18f, pivot = eye) {
                    drawCircle(ink, 4.4f, eye)
                    drawCircle(Color.White, 1.35f, eye + Offset(1f, -1.8f))
                }
            }
            drawPath(Path().apply {
                moveTo(43f, 68f)
                quadraticTo(50f, 71f, 58f, 68f)
                cubicTo(57f, 82f, 44f, 82f, 43f, 68f)
            }, ink)
            drawLine(Color(0xFFFF7650), Offset(49f, 76f), Offset(53f, 76f), 3f, StrokeCap.Round)
            if (achieved) {
                drawLine(amber, Offset(14f, 30f), Offset(7f, 26f), 4f, StrokeCap.Round)
                drawLine(amber, Offset(23f, 24f), Offset(20f, 16f), 4f, StrokeCap.Round)
            }
        }
    }
}
