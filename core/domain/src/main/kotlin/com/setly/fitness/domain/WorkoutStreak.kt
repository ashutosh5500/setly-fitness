package com.setly.fitness.domain

import com.setly.fitness.domain.settings.AppSettings
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters.previousOrSame

data class WorkoutStreak(
    val start: LocalDate,
    val days: Set<LocalDate>,
    val goal: Int,
    val nextGoal: Int,
    val weeks: Int,
    val best: Int,
    val freezes: Int,
    val protectedLastWeek: Boolean
)

fun AppSettings.withWeeklyGoal(start: LocalDate, goal: Int): AppSettings {
    require(goal in 2..6)
    val previous = streakGoals.toSortedMap().goalAt(start.minusWeeks(1))
    val updated = streakGoals.toMutableMap()
    if (previous == goal) updated.remove(start) else updated[start] = goal
    // A matching scheduled change is now redundant.
    val next = start.plusWeeks(1)
    if (updated[next] == goal) updated.remove(next)
    return copy(streakGoals = updated)
}

data class StreakWeek(val dates: List<LocalDate>, val completed: Int, val goal: Int)

fun WorkoutStreak.weekFor(date: LocalDate, settings: AppSettings): StreakWeek {
    val first = date.with(previousOrSame(settings.firstDayOfWeek))
    val dates = (0L..6L).map(first::plusDays)
    return StreakWeek(dates, dates.count { it in days }, settings.streakGoals.toSortedMap().goalAt(first))
}

private fun java.util.SortedMap<LocalDate, Int>.goalAt(start: LocalDate) =
    headMap(start.plusDays(1)).values.lastOrNull() ?: 3

fun workoutStreak(dates: Collection<LocalDate>, today: LocalDate, settings: AppSettings): WorkoutStreak {
    val boundary = previousOrSame(settings.firstDayOfWeek)
    val current = today.with(boundary)
    val goals = settings.streakGoals.toSortedMap()
    fun goal(start: LocalDate) = goals.goalAt(start)
    val days = dates.filterTo(mutableSetOf()) { it <= today }
    val counts = days.groupingBy { it.with(boundary) }.eachCount().toSortedMap()
    var weeks = 0
    var best = 0
    var freezes = 1
    var earned = 0
    var protectedLastWeek = false
    var previous = current
    // Skip empty spans in constant time, including long gaps in imported history.
    fun miss(count: Long, end: LocalDate) {
        if (weeks == 0 || count <= 0) return
        val used = minOf(count, freezes.toLong()).toInt()
        freezes -= used
        if (count > used) {
            weeks = 0
            earned = 0
        } else if (end == current) protectedLastWeek = true
    }
    for ((start, count) in counts) {
        miss((start.toEpochDay() - previous.toEpochDay()) / 7, start)
        previous = start.plusWeeks(1)
        if (count >= goal(start)) {
            weeks++
            best = maxOf(best, weeks)
            if (++earned == 4) {
                freezes = minOf(2, freezes + 1)
                earned = 0
            }
        } else if (start < current) miss(1, previous)
    }
    miss((current.toEpochDay() - previous.toEpochDay()) / 7, current)
    return WorkoutStreak(current, days, goal(current), goal(current.plusWeeks(1)),
        weeks, best, freezes, protectedLastWeek)
}
