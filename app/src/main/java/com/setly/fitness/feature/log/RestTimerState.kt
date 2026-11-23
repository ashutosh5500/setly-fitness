package com.setly.fitness.feature.log

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle

internal class RestTimerState(private val saved: SavedStateHandle) {
    val duration = saved.getStateFlow("restDurationSeconds", 90)
    val automatic = saved.getStateFlow("restAutoStart", false)
    val deadline = saved.getStateFlow("restDeadline", 0L)
    val paused = saved.getStateFlow("restPausedMillis", 0L)

    fun configure(seconds: Int, autoStart: Boolean) {
        require(seconds in 1..3600)
        saved["restDurationSeconds"] = seconds
        saved["restAutoStart"] = autoStart
    }

    fun start() {
        saved["restPausedMillis"] = 0L
        saved["restDeadline"] = SystemClock.elapsedRealtime() + duration.value * 1000L
    }

    fun startIfAutomatic() {
        if (automatic.value) start()
    }

    fun pause() {
        val remaining = deadline.value - SystemClock.elapsedRealtime()
        if (remaining <= 0L) return
        saved["restPausedMillis"] = remaining
        saved["restDeadline"] = 0L
    }

    fun resume() {
        val remaining = paused.value
        if (remaining <= 0L) return
        saved["restDeadline"] = SystemClock.elapsedRealtime() + remaining
        saved["restPausedMillis"] = 0L
    }

    fun stop() {
        saved["restDeadline"] = 0L
        saved["restPausedMillis"] = 0L
    }
}
