package com.setly.fitness.data

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.GoalDirection
import com.setly.fitness.domain.RoutineStartMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

private const val FORMAT = "setly-backup"
private const val FORMAT_VERSION = 1
private const val MAX_BYTES = 16 * 1024 * 1024

// Parents precede children for insertion. Restore deletes in the reverse order.
private val tables = listOf(
    "exercises", "workout_sets", "workout_comments", "routines", "routine_days",
    "routine_exercises", "routine_targets", "measurement_types", "measurement_entries", "measurement_goals"
)
private val booleanColumns = setOf("archived", "completed", "deleted", "routinePlanned")
private val intColumns = setOf("reps", "durationSeconds", "seconds", "position", "setCount")
private val positiveColumns = setOf("target", "value")

private data class BackupColumn(val name: String, val type: String, val required: Boolean)

internal class PreparedWorkoutBackup(
    val schemaVersion: Int,
    val tableRows: Map<String, List<List<Any?>>>
) {
    val workouts: Int get() = tableRows.getValue("workout_sets").size
    val routines: Int get() = tableRows.getValue("routines").size
    val measurements: Int get() = tableRows.getValue("measurement_entries").size
}

class WorkoutBackup(private val database: WorkoutDatabase) {
    internal suspend fun export(open: () -> OutputStream) = withContext(Dispatchers.IO) {
        val snapshot = database.runInTransaction<JSONObject> {
            val db = database.openHelper.writableDatabase
            val data = JSONObject()
            for (table in tables) {
                val columns = columns(db, table)
                val rows = JSONArray()
                val projection = columns.joinToString(",") { quote(it.name) }
                db.query("SELECT $projection FROM ${quote(table)}").use { cursor ->
                    while (cursor.moveToNext()) {
                        val row = JSONArray()
                        for (index in columns.indices) {
                            row.put(when (cursor.getType(index)) {
                                Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                                Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
                                Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
                                Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
                                else -> error("Unsupported value in $table")
                            })
                        }
                        rows.put(row)
                    }
                }
                data.put(table, rows)
            }
            JSONObject().put("format", FORMAT).put("version", FORMAT_VERSION)
                .put("schema", db.version).put("tables", data)
        }
        val bytes = snapshot.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES) { "This backup exceeds Setly's 16 MB file limit." }
        open().use { it.write(bytes) }
    }

    internal suspend fun inspect(open: () -> InputStream): PreparedWorkoutBackup = withContext(Dispatchers.IO) {
        val text = open().use(::readBackupText)
        val tokenizer = JSONTokener(text)
        val root = tokenizer.nextValue() as? JSONObject
        require(root != null && tokenizer.nextClean() == '\u0000' && root.optString("format") == FORMAT &&
            root.optInt("version") == FORMAT_VERSION) { "Choose a backup created by Setly." }

        val db = database.openHelper.writableDatabase
        val version = root.optInt("schema")
        require(version in 7..db.version) { "This backup was created with a different Setly database version." }
        val data = root.getJSONObject("tables")
        val expectedTables = if (version < 9) tables - "routine_targets" else tables
        require(data.keys().asSequence().toSet() == expectedTables.toSet()) { "The backup is missing data." }
        val snapshot = tables.associateWith { table ->
            if (table !in expectedTables) return@associateWith emptyList()
            val columns = columns(db, table)
            val rows = data.getJSONArray(table)
            List(rows.length()) { index ->
                val source = rows.getJSONArray(index)
                val row = if (version == 7 && table == "measurement_entries") {
                    require(source.length() == 3) { "Invalid row in measurement_entries." }
                    val date = source.get(0)
                    val typeId = source.get(1)
                    val target = JSONArray()
                    for (column in columns) {
                        target.put(when (column.name) {
                            "date" -> date
                            "typeId" -> typeId
                            "value" -> source.get(2)
                            "id" -> "local:$typeId:$date"
                            "comment", "time" -> ""
                            else -> error("Unexpected measurement column")
                        })
                    }
                    target
                } else if (version < 9 && (table == "routines" || table == "routine_exercises")) {
                    require(source.length() == columns.size - 1) { "Invalid row in $table." }
                    val target = JSONArray()
                    var field = 0
                    for (column in columns) {
                        target.put(when {
                            table == "routines" && column.name == "notes" -> ""
                            table == "routine_exercises" && column.name == "startMode" -> JSONObject.NULL
                            else -> source.get(field++)
                        })
                    }
                    target
                } else source
                require(row.length() == columns.size) { "Invalid row in $table." }
                columns.mapIndexed { field, column -> readValue(table, column, row.get(field)) }
            }
        }
        val typeColumns = columns(db, "measurement_types")
        val typeId = typeColumns.indexOfFirst { it.name == "id" }
        require(snapshot.getValue("measurement_types").any { it[typeId] == "body-weight" }) {
            "The backup is missing the body weight measurement type."
        }
        PreparedWorkoutBackup(db.version, snapshot)
    }

    internal suspend fun restore(snapshot: PreparedWorkoutBackup): Unit = withContext(Dispatchers.IO) {
        database.runInTransaction {
            val db = database.openHelper.writableDatabase
            require(db.version == snapshot.schemaVersion) { "The backup database version does not match." }
            for (table in tables.asReversed()) db.execSQL("DELETE FROM ${quote(table)}")
            for (table in tables) {
                val columns = columns(db, table)
                val names = columns.joinToString(",") { quote(it.name) }
                val arguments = columns.joinToString(",") { "?" }
                db.compileStatement("INSERT INTO ${quote(table)} ($names) VALUES ($arguments)").use { statement ->
                    for (row in snapshot.tableRows.getValue(table)) {
                        statement.clearBindings()
                        row.forEachIndexed { index, value ->
                            when (value) {
                                null -> statement.bindNull(index + 1)
                                is Long -> statement.bindLong(index + 1, value)
                                is Double -> statement.bindDouble(index + 1, value)
                                is String -> statement.bindString(index + 1, value)
                                else -> error("Unexpected backup value")
                            }
                        }
                        statement.executeInsert()
                    }
                }
            }
        }
    }
}

private fun columns(db: SupportSQLiteDatabase, table: String): List<BackupColumn> =
    db.query("PRAGMA table_info(${quote(table)})").use { cursor ->
        val name = cursor.getColumnIndexOrThrow("name")
        val type = cursor.getColumnIndexOrThrow("type")
        val required = cursor.getColumnIndexOrThrow("notnull")
        val primaryKey = cursor.getColumnIndexOrThrow("pk")
        buildList {
            while (cursor.moveToNext()) {
                add(BackupColumn(cursor.getString(name), cursor.getString(type),
                    cursor.getInt(required) != 0 || cursor.getInt(primaryKey) != 0))
            }
        }.sortedBy { it.name }
    }

private fun readValue(table: String, column: BackupColumn, value: Any): Any? {
    val field = column.name
    fun invalid(): Nothing = throw IllegalArgumentException("Invalid $field in $table.")
    if (value == JSONObject.NULL) {
        if (column.required) invalid()
        return null
    }
    return when (column.type) {
        "TEXT" -> {
            val text = value as? String ?: invalid()
            when (field) {
                "date" -> if (runCatching { LocalDate.parse(text).toString() }.getOrNull() != text) invalid()
                "type" -> if (ExerciseType.entries.none { it.name == text }) invalid()
                "direction" -> if (GoalDirection.entries.none { it.name == text }) invalid()
                "startMode" -> if (RoutineStartMode.entries.none { it != RoutineStartMode.TEMPLATE && it.name == text }) invalid()
                "id", "typeId", "exerciseId", "routineId", "dayId", "routineExerciseId", "name", "category" ->
                    if (text.isBlank()) invalid()
            }
            text
        }
        "INTEGER" -> {
            val number = when (value) {
                is Int -> value.toLong()
                is Long -> value
                else -> invalid()
            }
            if (field in booleanColumns && number !in 0L..1L) invalid()
            if (field in intColumns && number !in 0L..Int.MAX_VALUE.toLong()) invalid()
            if (field == "setCount" && number !in 0L..100L) invalid()
            number
        }
        "REAL" -> {
            val number = (value as? Number)?.toDouble() ?: invalid()
            if (!number.isFinite() || number < 0 || (field in positiveColumns && number == 0.0)) invalid()
            number
        }
        else -> invalid()
    }
}

private fun readBackupText(input: InputStream): String {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer)
        if (count == -1) break
        require(bytes.size() + count <= MAX_BYTES) { "This backup exceeds Setly's 16 MB file limit." }
        bytes.write(buffer, 0, count)
    }
    return bytes.toString(Charsets.UTF_8.name())
}

private fun quote(identifier: String): String = "\"${identifier.replace("\"", "\"\"")}\""
