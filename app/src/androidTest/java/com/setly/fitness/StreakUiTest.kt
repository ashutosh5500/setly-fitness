package com.setly.fitness

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.workoutStreak
import com.setly.fitness.feature.log.StreakCelebration
import com.setly.fitness.feature.log.StreakDetails
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StreakUiTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 12, 23)
    private val streak = workoutStreak(listOf(today, today.minusDays(1), today.minusDays(2)), today, AppSettings())

    @Test fun overviewKeepsEditingAndRulesOutOfTheWay() {
        compose.setContent { StreakDetails(streak, today, false, {}) { _, _ -> } }
        compose.onNodeWithContentDescription("31 December 2026", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Apply changes from").assertDoesNotExist()
        compose.onNodeWithContentDescription("How streaks work").performClick()
        compose.onNodeWithText("One completed set", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("December 2026").assertIsDisplayed()
    }

    @Test fun defaultsToCurrentWeek() {
        var saved: Pair<LocalDate, Int>? = null
        compose.setContent {
            StreakDetails(streak, today, false, {}) { date, goal -> saved = date to goal }
        }
        compose.onNodeWithText("Weekly goal").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Decrease weekly goal").performScrollTo().performClick()
        compose.onNodeWithText("Save goal").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(streak.start to 2, saved) }
    }

    @Test fun dismissCelebration() {
        val visible = mutableStateOf(true)
        compose.setContent {
            if (visible.value) StreakCelebration(streak) { visible.value = false }
        }
        compose.onNodeWithText("Weekly goal reached!").assertIsDisplayed()
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Weekly goal reached!").assertDoesNotExist()
    }

    @Test fun browseMonthAndChangeNextGoal() {
        var saved: Pair<LocalDate, Int>? = null
        compose.setContent {
            StreakDetails(streak, today, false, {}) { date, goal -> saved = date to goal }
        }
        compose.onNodeWithContentDescription("Previous month").performScrollTo().performClick()
        compose.onNodeWithText("November 2026").assertIsDisplayed()
        compose.onNodeWithText("Weekly goal").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Increase weekly goal").performScrollTo().performClick()
        compose.onNodeWithText("You already reached", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Next week").performScrollTo().performClick()
        compose.onNodeWithText("You already reached", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Save goal").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(streak.start.plusWeeks(1) to 4, saved) }
    }
}
