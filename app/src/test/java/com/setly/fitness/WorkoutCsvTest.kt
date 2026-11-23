package com.setly.fitness

import com.setly.fitness.domain.WorkoutExportRow
import com.setly.fitness.feature.log.writeWorkoutCsv
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutCsvTest {
    @Test fun keepsNumericColumnsAndQuotesSpreadsheetText() {
        val row = WorkoutExportRow(
            date = "2026-01-05",
            exercise = "Press, \"flat\"",
            category = "Chest",
            weightKg = 50.5,
            reps = 8,
            distanceKm = null,
            seconds = null,
            completed = true,
            setNote = "=1+1",
            workoutComment = "First line\nSecond line"
        )
        val text = buildString { writeWorkoutCsv(this, listOf(row)) }
        assertEquals(
            "2026-01-05,\"Press, \"\"flat\"\"\",\"Chest\",50.5,8,,,true,\"'=1+1\",\"First line\nSecond line\"\r\n",
            text.substringAfter("\r\n")
        )
    }
}
