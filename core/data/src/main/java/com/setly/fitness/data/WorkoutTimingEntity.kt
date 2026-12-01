package com.setly.fitness.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.setly.fitness.domain.WorkoutTiming
import java.time.Instant
import java.time.LocalDate

@Entity(tableName = "workout_timings")
data class WorkoutTimingEntity(
    @PrimaryKey val date: String,
    val startMs: Long,
    val endMs: Long?
) {
    fun toDomain() = WorkoutTiming(LocalDate.parse(date), Instant.ofEpochMilli(startMs), endMs?.let(Instant::ofEpochMilli))

    companion object {
        fun from(timing: WorkoutTiming) =
            WorkoutTimingEntity(timing.date.toString(), timing.start.toEpochMilli(), timing.end?.toEpochMilli())
    }
}
