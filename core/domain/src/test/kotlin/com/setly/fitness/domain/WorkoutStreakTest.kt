package com.setly.fitness.domain

import com.setly.fitness.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class WorkoutStreakTest {
    private val start = LocalDate.of(2026, 12, 28)
    private val settings = AppSettings()
    private fun week(i: Int) = (0L..2L).map { start.plusWeeks(i.toLong()).plusDays(it) }
    private fun result(days: List<LocalDate>, week: Long) =
        workoutStreak(days, start.plusWeeks(week), settings)

    @Test fun defaultWeekIncludesSundayAndResetsOnMonday() {
        val sunday = start.plusDays(6)
        assertEquals(start, workoutStreak(listOf(sunday), sunday, settings).start)
        assertEquals(start.plusWeeks(1), workoutStreak(listOf(sunday), sunday.plusDays(1), settings).start)
    }

    @Test fun immediateAndScheduledGoalsRespectHistoryAcrossNewYear() {
        val today = start.plusDays(2)
        val days = week(-1) + week(0)
        val next = start.plusWeeks(1)
        val scheduled = settings.withWeeklyGoal(next, 5)
        assertEquals(2, workoutStreak(days, today, scheduled).weeks)
        val raised = scheduled.withWeeklyGoal(start, 4)
        val state = workoutStreak(days, today, raised)
        assertEquals(1, state.weeks)
        assertEquals(5, state.nextGoal)
        assertEquals(3, state.weekFor(start.minusDays(1), raised).goal)
        assertEquals(2, workoutStreak(days, today, raised.withWeeklyGoal(start, 2)).weeks)
        val cancelled = scheduled.withWeeklyGoal(next, 3)
        assertEquals(4, workoutStreak(days, today, cancelled.withWeeklyGoal(start, 4)).nextGoal)
    }

    @Test fun browsingWeeksUsesSelectedDatesAndTheirGoal() {
        val today = LocalDate.of(2026, 12, 20)
        val prefs = AppSettings(firstDayOfWeek = DayOfWeek.SUNDAY, streakGoals = mapOf(today to 4))
        val dates = listOf(today.minusDays(6), today.minusDays(3), today.plusDays(1))
        val streak = workoutStreak(dates, today, prefs)
        val previous = streak.weekFor(today.minusDays(1), prefs)
        assertEquals(today.minusWeeks(1), previous.dates.first())
        assertEquals(2, previous.completed)
        assertEquals(3, previous.goal)
        assertEquals(0, streak.weekFor(today, prefs).completed)
        assertEquals(4, streak.weekFor(today, prefs).goal)
        val refreshed = workoutStreak(dates + today, today, prefs)
        assertEquals(1, refreshed.weekFor(today, prefs).completed)
        assertEquals(2, refreshed.weekFor(today.minusWeeks(1), prefs).completed)
    }

    @Test fun uniqueDaysAndFutureDates() {
        val state = result(week(0) + start, 0)
        assertEquals(setOf(start), state.days)
        assertEquals(0, state.weeks)
        assertEquals(1, state.freezes)
    }

    @Test fun freezeOnlyAfterWeekEnds() {
        assertEquals(1, result(week(0), 1).freezes)
        val frozen = result(week(0) + week(1).first(), 2)
        assertTrue(frozen.protectedLastWeek)
        assertEquals(1, frozen.weeks)
        assertEquals(0, frozen.freezes)
        assertEquals(0, result(week(0), 3).weeks)
        assertEquals(1, result(week(0), 3).best)
    }

    @Test fun rewardsAreCappedAndHistoryRecalculates() {
        val days = (0..7).flatMap(::week)
        assertEquals(2, result(days, 8).freezes)
        assertEquals(8, result(days, 10).weeks)
        assertEquals(7, result(days.drop(1), 8).weeks)
        assertEquals(0, result(days, 11).weeks)
    }

    @Test fun newGoalLeavesEarlierWeeksIntact() {
        val changed = settings.copy(streakGoals = mapOf(start.plusWeeks(1) to 4))
        val state = workoutStreak(week(0) + week(1), start.plusWeeks(2), changed)
        assertEquals(1, state.weeks)
        assertEquals(4, state.goal)
        assertEquals(0, state.freezes)
    }
}
