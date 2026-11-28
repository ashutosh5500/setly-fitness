package com.setly.fitness

import com.setly.fitness.data.FitNotesImport
import com.setly.fitness.data.readFitNotesExport
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.MeasurementExportRow
import com.setly.fitness.domain.WorkoutExportRow
import com.setly.fitness.feature.log.writeMeasurementCsv
import java.time.LocalDate
import com.setly.fitness.feature.log.writeWorkoutCsv
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutCsvTest {
    @Test fun importsNativeExportsWithSetIdentityAndNotes() {
        val row = WorkoutExportRow("2026-01-05", "Press", "Chest", 50.0, null, null, null,
            false, "'=1+1", "Session note", ExerciseType.WEIGHT_REPS.name, true, "original-id")
        val input = buildString { writeWorkoutCsv(this, listOf(row)) }.byteInputStream()
        val imported = (readFitNotesExport(input) as FitNotesImport.Backup).data
        val entry = imported.sets.single()
        assertEquals(ExerciseType.WEIGHT_REPS, entry.type)
        assertEquals("original-id", entry.set.id)
        assertEquals("'=1+1", entry.set.note)
        assertEquals(true, entry.set.routinePlanned)
        assertEquals(false, entry.set.completed)
        assertEquals("Session note", imported.workoutComments[LocalDate.of(2026, 1, 5)])
    }

    @Test fun roundTripsMeasurementExportWithTimeAndNotes() {
        val row = MeasurementExportRow("2026-01-05", "08:05", "Body weight", 80.5, "kg", "First\nreading")
        val input = buildString { writeMeasurementCsv(this, listOf(row)) }.byteInputStream()
        val entry = (readFitNotesExport(input) as FitNotesImport.Measurements).rows.single()
        assertEquals("08:05", entry.time)
        assertEquals("Body weight", entry.name)
        assertEquals(80.5, entry.value, 0.0)
        assertEquals("First\nreading", entry.comment)
    }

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
            "2026-01-05,\"Press, \"\"flat\"\"\",\"Chest\",50.5,8,,,true,\"'=1+1\",\"First line\nSecond line\",,false,\"\"\r\n",
            text.substringAfter("\r\n")
        )
    }
}
