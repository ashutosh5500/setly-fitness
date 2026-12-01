package com.setly.fitness.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

data class WorkoutTiming(val date: LocalDate, val start: Instant, val end: Instant? = null) {
    init { require(end == null || end >= start) { "End time must be on or after start time." } }

    fun elapsedSeconds(now: Instant): Long = Duration.between(start, end ?: now).seconds.coerceAtLeast(0)
}
