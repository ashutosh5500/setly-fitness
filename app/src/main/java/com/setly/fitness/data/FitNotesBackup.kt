package com.setly.fitness.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.FitNotesBackupData
import com.setly.fitness.domain.FitNotesMeasurementGoal
import com.setly.fitness.domain.GoalDirection
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.WorkoutSet
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import java.time.OffsetDateTime
import com.setly.fitness.domain.WorkoutTiming
import java.time.format.DateTimeParseException

private val sqliteHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
private const val MAX_BACKUP_BYTES = 64L * 1024 * 1024
private const val MAX_BACKUP_ROWS = 100_000

// Numeric IDs in FitNotes 25.1 are stored independently of Setly's enum order.
internal val fitNotesExerciseTypes = listOf(
    ExerciseType.WEIGHT_REPS, ExerciseType.DISTANCE_TIME, ExerciseType.WEIGHT_DISTANCE,
    ExerciseType.WEIGHT_TIME, ExerciseType.REPS_DISTANCE, ExerciseType.REPS_TIME,
    ExerciseType.WEIGHT, ExerciseType.REPS, ExerciseType.DISTANCE, ExerciseType.TIME
)

internal fun readFitNotesFile(input: InputStream, cacheDir: File): FitNotesImport {
    val stream = input.buffered()
    stream.mark(sqliteHeader.size)
    val isDatabase = sqliteHeader.all { stream.read() == it.toInt() }
    stream.reset()
    if (!isDatabase) return readFitNotesExport(stream)

    val copy = File.createTempFile("fitnotes-import-", ".db", cacheDir)
    try {
        copy.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var bytes = 0L
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                bytes += count
                require(bytes <= MAX_BACKUP_BYTES) { "This backup exceeds Setly's 64 MB import limit." }
                output.write(buffer, 0, count)
            }
        }
        return SQLiteDatabase.openDatabase(
            copy.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        ).use(::readFitNotesBackup)
    } finally {
        SQLiteDatabase.deleteDatabase(copy)
    }
}

private fun readFitNotesBackup(db: SQLiteDatabase): FitNotesImport.Backup {
    val tables = db.rawQuery("SELECT lower(name) FROM sqlite_master WHERE type = 'table' AND rootpage > 0", null)
        .use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }
    require(tables.containsAll(listOf("training_log", "exercise", "category", "comment",
        "measurementrecord", "measurement", "measurementunit"))) { "Choose a FitNotes 25.1 backup or a FitNotes CSV." }

    val setOccurrences = hashMapOf<List<String>, Int>()
    val sets = db.readHistory(
        """
        SELECT t.date, e.name, c.name, e.exercise_type_id, t.metric_weight, t.reps,
            t.distance, t.unit, t.duration_seconds, t.is_pending_update,
            (SELECT co.comment FROM Comment co WHERE co.owner_id = t._id AND co.owner_type_id = 1
                ORDER BY co._id DESC LIMIT 1)
        FROM training_log t
        LEFT JOIN exercise e ON e._id = t.exercise_id
        LEFT JOIN Category c ON c._id = e.category_id
        ORDER BY t.date, t._id
        """.trimIndent(), "workout set"
    ) { row ->
        val date = LocalDate.parse(row.getString(0))
        val name = row.getString(1)?.trim().orEmpty()
        val category = row.getString(2)?.trim().orEmpty()
        val type = fitNotesExerciseTypes.getOrNull(row.integer(3)) ?: throw IllegalArgumentException()
        val planned = row.integer(9) == 1
        val set = WorkoutSet(
            id = "",
            exerciseId = "",
            date = date,
            weightKg = if (LogField.WEIGHT in type.fields) row.decimal(4) else null,
            reps = if (LogField.REPS in type.fields) row.integer(5) else null,
            distanceKm = if (LogField.DISTANCE in type.fields) distanceKm(row.decimal(6), row.integer(7)) else null,
            durationSeconds = if (LogField.TIME in type.fields) row.integer(8) else null,
            note = row.getString(10).orEmpty(),
            completed = !planned,
            routinePlanned = planned
        )
        fitNotesSet(name, category, type, set, setOccurrences)
    }

    val measurementOccurrences = hashMapOf<List<String>, Int>()
    val measurements = db.readHistory(
        """
        SELECT mr.date, mr.time, m.name, mu.short_name, mr.value, mr.comment
        FROM MeasurementRecord mr
        LEFT JOIN Measurement m ON m._id = mr.measurement_id
        LEFT JOIN MeasurementUnit mu ON mu._id = m.unit_id
        ORDER BY mr.date, mr.time, mr._id
        """.trimIndent(), "measurement", MAX_BACKUP_ROWS - sets.size
    ) { row ->
        require(!row.isNull(3))
        fitNotesMeasurement(
            LocalDate.parse(row.getString(0)), row.getString(1).orEmpty().trim(),
            row.getString(2)?.trim().orEmpty(), row.getString(3).trim(), row.decimal(4),
            row.getString(5).orEmpty(), measurementOccurrences
        )
    }
    var remaining = MAX_BACKUP_ROWS - sets.size - measurements.size
    val workoutComments = if ("workoutcomment" in tables) {
        val comments = db.readHistory(
            "SELECT date, comment FROM WorkoutComment WHERE trim(comment) <> '' ORDER BY _id",
            "workout comment", remaining
        ) { row -> LocalDate.parse(row.getString(0)) to row.getString(1) }
        remaining -= comments.size
        comments.groupBy({ it.first }, { it.second }).mapValues { (_, notes) ->
            notes.distinct().joinToString("\n\n")
        }
    } else {
        emptyMap()
    }

    val goalColumns = db.rawQuery("PRAGMA table_info(Measurement)", null).use { cursor ->
        buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
    }
    val measurementGoals = if (goalColumns.containsAll(listOf("goal_type", "goal_value"))) {
        db.readHistory(
            """
            SELECT m.name, mu.short_name, m.goal_type, m.goal_value
            FROM Measurement m
            LEFT JOIN MeasurementUnit mu ON mu._id = m.unit_id
            WHERE m.goal_type <> 0
            ORDER BY m._id
            """.trimIndent(), "measurement goal", remaining
        ) { row ->
            val name = row.getString(0).trim()
            val unit = row.getString(1)?.trim() ?: throw IllegalArgumentException()
            val direction = when (row.integer(2)) {
                1 -> GoalDirection.AT_LEAST
                2 -> GoalDirection.AT_MOST
                3 -> GoalDirection.EXACT
                else -> throw IllegalArgumentException()
            }
            val target = row.decimal(3)
            require(name.isNotBlank() && target.isFinite() && target > 0)
            FitNotesMeasurementGoal(name, unit, target, direction)
        }
    } else {
        emptyList()
    }

    val routines = readFitNotesRoutines(db, tables, remaining - measurementGoals.size)
    val exerciseGoals = if ("goal" in tables) {
        readFitNotesExerciseGoals(db, remaining - measurementGoals.size - routines.size)
    } else emptyList()
    val workoutTimings = if ("workouttime" in tables) {
        db.readHistory(
            """
            SELECT workout_date, start_date_time, end_date_time
            FROM WorkoutTime
            WHERE _id IN (SELECT MAX(_id) FROM WorkoutTime GROUP BY workout_date)
            ORDER BY workout_date
            """.trimIndent(), "workout time", remaining - measurementGoals.size - routines.size - exerciseGoals.size
        ) { row ->
            WorkoutTiming(
                LocalDate.parse(row.getString(0)),
                OffsetDateTime.parse(row.getString(1)).toInstant(),
                row.getString(2)?.takeIf { it.isNotBlank() }?.let { OffsetDateTime.parse(it).toInstant() }
            )
        }
    } else emptyList()
    val workoutGroups = if (tables.containsAll(listOf("workoutgroup", "workoutgroupexercise"))) {
        readFitNotesWorkoutGroups(db, remaining - measurementGoals.size - routines.size - exerciseGoals.size - workoutTimings.size)
    } else emptyList()
    val repMaxFavourites = if ("repmaxgridfavourite" in tables) {
        readFitNotesRepMaxFavourites(db, remaining - measurementGoals.size - routines.size -
            exerciseGoals.size - workoutTimings.size - workoutGroups.size)
    } else emptyList()
    val preferences = if ("settings" in tables) readFitNotesPreferences(db) else null
    require(sets.isNotEmpty() || measurements.isNotEmpty() || workoutComments.isNotEmpty() ||
        measurementGoals.isNotEmpty() || routines.isNotEmpty() || exerciseGoals.isNotEmpty() || workoutTimings.isNotEmpty() || workoutGroups.isNotEmpty() || repMaxFavourites.isNotEmpty() || preferences != null) { "This backup contains no supported entries." }
    return FitNotesImport.Backup(
        FitNotesBackupData(sets, measurements, workoutComments, measurementGoals, routines, exerciseGoals, workoutTimings, workoutGroups, repMaxFavourites), preferences
    )
}

internal fun <T> SQLiteDatabase.readHistory(
    sql: String,
    label: String,
    limit: Int = MAX_BACKUP_ROWS,
    convert: (Cursor) -> T
): List<T> = rawQuery(sql, null).use { cursor ->
    buildList {
        while (cursor.moveToNext()) {
            require(size < limit) { "This backup exceeds Setly's 100,000-entry import limit." }
            try {
                add(convert(cursor))
            } catch (_: DateTimeParseException) {
                throw IllegalArgumentException("FitNotes $label ${size + 1} has an invalid date.")
            } catch (_: IllegalArgumentException) {
                throw IllegalArgumentException("FitNotes $label ${size + 1} has an invalid name, value or unit.")
            }
        }
    }
}

internal fun Cursor.integer(column: Int): Int {
    require(getType(column) == Cursor.FIELD_TYPE_INTEGER)
    val value = getLong(column)
    require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
    return value.toInt()
}

internal fun Cursor.decimal(column: Int): Double {
    require(getType(column) == Cursor.FIELD_TYPE_FLOAT || getType(column) == Cursor.FIELD_TYPE_INTEGER)
    return getDouble(column)
}

internal fun distanceKm(value: Double, unit: Int): Double = when (unit) {
    2 -> value / 1000.0
    3 -> value
    4 -> value * 0.0003048
    5 -> value * 1.609344
    0 -> value.also { require(it == 0.0) }
    else -> throw IllegalArgumentException()
}
