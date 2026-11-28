package com.setly.fitness

import android.os.SystemClock
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.feature.log.RestTimerSettings
import com.setly.fitness.feature.log.RestTimerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RestTimerServiceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun serviceCompletesCountdownAndUsesPersistedExerciseDuration() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val timer = RestTimerState(SavedStateHandle(), context)
        val original = timer.settings.value
        val exerciseId = "rest-timer-service-test"
        compose.setContent { Text("Rest timer test") }
        try {
            compose.runOnIdle {
                val quiet = RestTimerSettings(seconds = 40, sound = false, vibrate = false)
                timer.configure(quiet, null, false)
                timer.configure(quiet.copy(seconds = 2), exerciseId, true)
                val reopened = RestTimerState(SavedStateHandle(), context)
                assertEquals(40, reopened.duration(null))
                assertEquals(2, reopened.duration(exerciseId))
                reopened.start(exerciseId)
                val remaining = reopened.countdown.value.deadline - SystemClock.elapsedRealtime()
                assertTrue(remaining in 1..2000)
            }
            compose.waitUntil(8000) { timer.countdown.value.completed }
            assertEquals(0L, timer.countdown.value.deadline)
        } finally {
            compose.runOnIdle {
                timer.stop()
                timer.configure(original, null, false)
                timer.configure(original, exerciseId, false)
            }
        }
    }
}
