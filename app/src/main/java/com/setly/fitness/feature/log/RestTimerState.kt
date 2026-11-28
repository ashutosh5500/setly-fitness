package com.setly.fitness.feature.log

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class RestTimerSettings(
    val seconds: Int = 60,
    val automatic: Boolean = false,
    val sound: Boolean = true,
    val vibrate: Boolean = true,
    val volume: Int = 80
)

internal data class RestCountdown(
    val deadline: Long = 0,
    val pausedMillis: Long = 0,
    val completed: Boolean = false,
    val settings: RestTimerSettings = RestTimerSettings()
)

internal object RestTimerSession {
    val countdown = MutableStateFlow(RestCountdown())
}

internal class RestTimerState(saved: SavedStateHandle, context: Context? = null) {
    private val app = context?.applicationContext
    private val preferences = app?.getSharedPreferences("rest_timer", Context.MODE_PRIVATE)
    private val session = if (app == null) MutableStateFlow(RestCountdown()) else RestTimerSession.countdown
    private val mutableSettings = MutableStateFlow(RestTimerSettings(
        seconds = preferences?.getInt("duration", saved.get<Int>("restDurationSeconds") ?: 60)
            ?: saved.get<Int>("restDurationSeconds") ?: 60,
        automatic = preferences?.getBoolean("automatic", saved.get<Boolean>("restAutoStart") ?: false)
            ?: saved.get<Boolean>("restAutoStart") ?: false,
        sound = preferences?.getBoolean("sound", true) ?: true,
        vibrate = preferences?.getBoolean("vibrate", true) ?: true,
        volume = preferences?.getInt("volume", 80) ?: 80
    ))
    val settings = mutableSettings.asStateFlow()
    val countdown = session.asStateFlow()

    fun duration(exerciseId: String?): Int = exerciseId?.let {
        preferences?.getInt("exercise.$it", 0)?.takeIf { duration -> duration in 1..3600 }
    } ?: settings.value.seconds

    fun configure(options: RestTimerSettings, exerciseId: String?, useExerciseDuration: Boolean) {
        require(options.seconds in 1..3600 && options.volume in 0..100)
        val global = if (exerciseId != null) options.copy(seconds = settings.value.seconds) else options
        mutableSettings.value = global
        preferences?.edit {
            putInt("duration", global.seconds)
            putBoolean("automatic", global.automatic)
            putBoolean("sound", global.sound)
            putBoolean("vibrate", global.vibrate)
            putInt("volume", global.volume)
            if (exerciseId != null) {
                if (useExerciseDuration) putInt("exercise.$exerciseId", options.seconds)
                else remove("exercise.$exerciseId")
            }
        }
    }

    fun hasExerciseDuration(exerciseId: String): Boolean =
        preferences?.contains("exercise.$exerciseId") == true

    fun start(exerciseId: String? = null) {
        session.value = RestCountdown(SystemClock.elapsedRealtime() + duration(exerciseId) * 1000L,
            settings = settings.value)
        startService()
    }

    fun startIfAutomatic(exerciseId: String) {
        if (settings.value.automatic) start(exerciseId)
    }

    fun pause() {
        val state = session.value
        val remaining = state.deadline - SystemClock.elapsedRealtime()
        if (remaining > 0) session.value = state.copy(deadline = 0, pausedMillis = remaining)
    }

    fun resume() {
        val state = session.value
        if (state.pausedMillis <= 0) return
        session.value = state.copy(deadline = SystemClock.elapsedRealtime() + state.pausedMillis, pausedMillis = 0)
        startService()
    }

    fun stop() {
        session.value = RestCountdown()
    }

    private fun startService() {
        app?.let(::refreshNotification)
    }

    companion object {
        fun refreshNotification(context: Context) {
            if (RestTimerSession.countdown.value.deadline <= SystemClock.elapsedRealtime()) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, RestTimerService::class.java))
            } catch (_: IllegalStateException) {
                // A set can finish saving as the app leaves the foreground. The in-app deadline remains available.
            }
        }
    }
}
