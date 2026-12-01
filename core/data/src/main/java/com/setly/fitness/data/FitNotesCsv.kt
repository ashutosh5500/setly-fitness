package com.setly.fitness.data

import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.FitNotesBackupData
import com.setly.fitness.domain.FitNotesMeasurement
import com.setly.fitness.domain.FitNotesSet
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.storedWeight
import com.setly.fitness.domain.validateSet
import java.io.InputStream
import java.io.Reader
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

private val columns = listOf("Date", "Exercise", "Category", "Weight", "Weight Unit",
    "Reps", "Distance", "Distance Unit", "Time")
private const val MAX_CSV_CHARS = 16 * 1024 * 1024
private const val MAX_CSV_ROWS = 100_000

private val measurementColumns = listOf("Date", "Time", "Measurement", "Value", "Unit")

sealed interface FitNotesImport {
    data class Workouts(val rows: List<FitNotesSet>) : FitNotesImport
    data class Measurements(val rows: List<FitNotesMeasurement>) : FitNotesImport
    data class Backup(val data: FitNotesBackupData, val preferences: FitNotesPreferences? = null) : FitNotesImport
}

internal fun readFitNotesCsv(input: InputStream): List<FitNotesSet> =
    (readFitNotesExport(input) as? FitNotesImport.Workouts)?.rows
        ?: throw IllegalArgumentException("Choose a FitNotes workout CSV.")

internal fun readFitNotesExport(input: InputStream): FitNotesImport =
    input.bufferedReader(Charsets.UTF_8).use {
        val parser = CsvRecords(it)
        val header = parser.next() ?: throw IllegalArgumentException("The CSV is empty.")
        val occurrences = HashMap<List<String>, Int>()
        when {
            header == legacyWorkoutCsvColumns || header == setlyWorkoutCsvColumns -> {
                val comments = linkedMapOf<LocalDate, MutableSet<String>>()
                val extended = header == setlyWorkoutCsvColumns
                val sets = readRows(parser, header.size) { row ->
                    val set = toSetlyWorkout(row, extended, occurrences)
                    decodeSetlyText(row[9]).takeIf { it.isNotBlank() }?.let { note ->
                        comments.getOrPut(set.set.date, ::linkedSetOf).add(note)
                    }
                    set
                }
                FitNotesImport.Backup(FitNotesBackupData(sets, emptyList(),
                    comments.mapValues { (_, notes) -> notes.joinToString("\n\n") }, emptyList()))
            }
            header == setlyMeasurementCsvColumns -> {
                FitNotesImport.Measurements(readRows(parser, header.size) { row ->
                    toMeasurement(row.mapIndexed { index, value ->
                        if (index in listOf(1, 2, 4, 5)) decodeSetlyText(value) else value
                    }, occurrences)
                })
            }
            header == columns || header == columns + "Comment" -> {
                FitNotesImport.Workouts(readRows(parser, header.size) { row -> toFitNotesSet(row, occurrences) })
            }
            header == measurementColumns || header == measurementColumns + "Comment" -> {
                FitNotesImport.Measurements(readRows(parser, header.size) { row -> toMeasurement(row, occurrences) })
            }
            else -> throw IllegalArgumentException("Choose a Setly or FitNotes workout or measurement CSV.")
        }
    }

private fun <T> readRows(parser: CsvRecords, columnCount: Int, convert: (List<String>) -> T): List<T> = buildList {
    while (true) {
        val row = parser.next() ?: break
        if (row.size == 1 && row[0].isBlank()) continue
        require(size < MAX_CSV_ROWS) { "This CSV exceeds Setly's 100,000-entry import limit." }
        val recordNumber = size + 2
        val item = try {
            require(row.size == columnCount)
            convert(row)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("CSV record $recordNumber has an invalid name, date, value or unit.")
        }
        add(item)
    }
    require(isNotEmpty()) { "The CSV contains no entries." }
}

private fun decodeSetlyText(text: String): String =
    if (text.startsWith("'") && text.drop(1).trimStart().firstOrNull() in setOf('=', '+', '-', '@', '\'')) text.drop(1)
    else text

private fun toSetlyWorkout(row: List<String>, extended: Boolean, occurrences: MutableMap<List<String>, Int>): FitNotesSet {
    val date = runCatching { LocalDate.parse(row[0]) }.getOrElse { throw IllegalArgumentException() }
    val name = decodeSetlyText(row[1])
    val category = decodeSetlyText(row[2])
    val weight = optionalDecimal(row[3])
    val reps = row[4].takeIf { it.isNotBlank() }?.let { it.toIntOrNull() ?: throw IllegalArgumentException() }
    val distance = optionalDecimal(row[5])
    val seconds = row[6].takeIf { it.isNotBlank() }?.let { it.toIntOrNull() ?: throw IllegalArgumentException() }
    val completed = row[7].toBooleanStrict()
    val planned = extended && row[11].toBooleanStrict()
    val inferredFields = buildSet {
        if (weight != null) add(LogField.WEIGHT)
        if (reps != null) add(LogField.REPS)
        if (distance != null) add(LogField.DISTANCE)
        if (seconds != null) add(LogField.TIME)
    }
    val type = row.getOrNull(10)?.takeIf { it.isNotBlank() }?.let(ExerciseType::valueOf)
        ?: ExerciseType.entries.firstOrNull { it.fields.toSet() == inferredFields }
        ?: throw IllegalArgumentException()
    require(inferredFields.all { it in type.fields })
    val note = decodeSetlyText(row[8])
    val set = WorkoutSet("", "", date, weight, reps, distance, seconds, note, completed, routinePlanned = planned)
    val identity = row.take(9) + type.name
    val id = row.getOrNull(12)?.let(::decodeSetlyText)?.takeIf { it.isNotBlank() }
        ?: importedId("setly-csv", identity, occurrences)
    require(id.length <= 256 && id.none { it.isISOControl() })
    require(name.isNotBlank() && category.isNotBlank())
    require(
        if (completed) validateSet(Exercise("", name, category, type), set)
        else type.fields.mapNotNull(set::value).all { it.isFinite() && it >= 0 }
    )
    return FitNotesSet(name, category, type, set.copy(id = id))
}

private fun toMeasurement(row: List<String>, occurrences: MutableMap<List<String>, Int>): FitNotesMeasurement {
    val date = runCatching { LocalDate.parse(row[0].trim()) }.getOrElse { throw IllegalArgumentException() }
    val time = row[1].trim()
    val name = row[2].trim()
    val unit = row[4].trim()
    val value = row[3].trim().toDoubleOrNull() ?: throw IllegalArgumentException()
    val comment = row.getOrNull(5).orEmpty()
    return fitNotesMeasurement(date, time, name, unit, value, comment, occurrences)
}

internal fun fitNotesMeasurement(
    date: LocalDate,
    time: String,
    name: String,
    unit: String,
    value: Double,
    comment: String,
    occurrences: MutableMap<List<String>, Int>
): FitNotesMeasurement {
    require(name.isNotBlank() && value.isFinite() && value > 0)
    require(time.length <= 32 && time.none { it.isISOControl() })
    val identity = listOf(date.toString(), time, name, value.toString(), unit, comment)
    val id = importedId("fitnotes-measurement", identity, occurrences)
    return FitNotesMeasurement(id, name, unit, date, time, value, comment)
}

private fun importedId(prefix: String, identity: List<String>, occurrences: MutableMap<List<String>, Int>): String {
    val occurrence = (occurrences[identity] ?: 0) + 1
    occurrences[identity] = occurrence
    return UUID.nameUUIDFromBytes(
        ("$prefix:" + identity.joinToString("") { "${it.length}:$it" } + ":$occurrence").toByteArray(Charsets.UTF_8)
    ).toString()
}

private fun toFitNotesSet(row: List<String>, occurrences: MutableMap<List<String>, Int>): FitNotesSet {
    val date = runCatching { LocalDate.parse(row[0].trim()) }.getOrElse { throw IllegalArgumentException() }
    val name = row[1].trim()
    val category = row[2].trim()
    require(name.isNotBlank() && category.isNotBlank())
    val weightUnit = row[4].trim().lowercase(Locale.ROOT)
    val weight = optionalDecimal(row[3])?.let {
        when (weightUnit) {
            "kg", "kgs" -> it
            "lb", "lbs" -> UnitSystem.IMPERIAL.storedWeight(it)
            else -> throw IllegalArgumentException()
        }
    }
    val reps = row[5].trim().takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: throw IllegalArgumentException() }
    val distance = optionalDecimal(row[6])?.let {
        when (row[7].trim().lowercase(Locale.ROOT)) {
            "m" -> it / 1000.0
            "km" -> it
            "ft" -> it * 0.0003048
            "mi" -> it * 1.609344
            else -> throw IllegalArgumentException()
        }
    }
    val seconds = row[8].trim().takeIf { it.isNotEmpty() }?.let(::durationSeconds)
    val fields = buildList {
        if (weight != null) add(LogField.WEIGHT)
        if (reps != null) add(LogField.REPS)
        if (distance != null) add(LogField.DISTANCE)
        if (seconds != null) add(LogField.TIME)
    }
    val type = ExerciseType.entries.firstOrNull { it.fields.toSet() == fields.toSet() }
        ?: throw IllegalArgumentException()
    val note = row.getOrNull(9).orEmpty()
    return fitNotesSet(name, category, type, WorkoutSet("", "", date, weight, reps, distance, seconds, note), occurrences)
}

internal fun fitNotesSet(
    name: String,
    category: String,
    type: ExerciseType,
    set: WorkoutSet,
    occurrences: MutableMap<List<String>, Int>
): FitNotesSet {
    require(name.isNotBlank() && category.isNotBlank())
    val isBlankPlannedSet = set.routinePlanned && type.fields.all { set.value(it) == 0.0 }
    require(isBlankPlannedSet || validateSet(Exercise("", name, category, type), set))
    val identity = listOf(set.date.toString(), name, category, set.weightKg?.toString().orEmpty(), set.reps?.toString().orEmpty(),
        set.distanceKm?.toString().orEmpty(), set.durationSeconds?.toString().orEmpty(), set.note)
    val id = importedId("fitnotes-set", identity, occurrences)
    return FitNotesSet(name, category, type, set.copy(id = id))
}

private fun optionalDecimal(value: String): Double? =
    value.trim().takeIf { it.isNotEmpty() }?.let { it.toDoubleOrNull() ?: throw IllegalArgumentException() }

private fun durationSeconds(text: String): Int {
    val values = text.split(':').map { it.toIntOrNull() ?: throw IllegalArgumentException() }
    require(values.size in 1..3 && values.all { it >= 0 } && values.drop(1).all { it < 60 })
    val seconds = values.fold(0L) { total, value -> total * 60 + value }
    require(seconds <= Int.MAX_VALUE)
    return seconds.toInt()
}

private class CsvRecords(private val reader: Reader) {
    private var charsRead = 0
    private var next = readChar()

    init { if (next == 0xFEFF) advance() }

    fun next(): List<String>? {
        if (next == -1) return null
        return buildList {
            while (true) {
                add(readField())
                require(size <= setlyWorkoutCsvColumns.size) { "The CSV has too many columns." }
                when (next) {
                    ','.code -> advance()
                    '\r'.code -> {
                        advance()
                        if (next == '\n'.code) advance()
                        break
                    }
                    '\n'.code -> { advance(); break }
                    -1 -> break
                    else -> throw IllegalArgumentException("The CSV contains an incorrectly quoted field.")
                }
            }
        }
    }

    private fun readField(): String = buildString {
        if (next == '"'.code) {
            advance()
            while (true) {
                require(next != -1) { "The CSV ends inside a quoted field." }
                if (next == '"'.code) {
                    advance()
                    if (next != '"'.code) break
                }
                append(next.toChar())
                advance()
            }
        } else {
            while (next != -1 && next != ','.code && next != '\r'.code && next != '\n'.code) {
                require(next != '"'.code) { "The CSV contains an incorrectly quoted field." }
                append(next.toChar())
                advance()
            }
        }
    }

    private fun advance() { next = readChar() }

    private fun readChar(): Int {
        val value = reader.read()
        if (value != -1) require(++charsRead <= MAX_CSV_CHARS) { "This CSV exceeds Setly's import size limit." }
        return value
    }
}
