package com.setly.fitness.data

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import com.setly.fitness.domain.ExerciseGoalMetric
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.GoalDirection
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
    "routine_exercises", "routine_targets", "measurement_types", "measurement_entries", "measurement_goals", "exercise_goals", "workout_timings", "workout_groups", "workout_group_members", "rep_max_favourites", "routine_groups", "routine_group_members", "routine_set_logs"
)
private val booleanColumns = setOf("archived", "completed", "deleted", "routinePlanned", "autoAdvance", "startRestTimer", "isDefault")
private val intColumns = setOf("reps", "durationSeconds", "seconds", "position", "setCount", "minimumReps")
private val positiveColumns = setOf("target", "value")

private data class BackupColumn(val name: String, val type: String, val required: Boolean)

class PreparedWorkoutBackup internal constructor(
    internal val schemaVersion: Int,
    internal val tableRows: Map<String, List<List<Any?>>>,
    val appSettings: AppSettings? = null
) {
    val workouts: Int get() = tableRows.getValue("workout_sets").size
    val routines: Int get() = tableRows.getValue("routines").size
    val measurements: Int get() = tableRows.getValue("measurement_entries").size
    val groups: Int get() = tableRows.getValue("workout_groups").size
    val timings: Int get() = tableRows.getValue("workout_timings").size
    val comments: Int get() = tableRows.getValue("workout_comments").size
    val goals: Int get() = tableRows.getValue("exercise_goals").size + tableRows.getValue("measurement_goals").size
}

class WorkoutBackup(private val database: WorkoutDatabase, private val settings: SettingsRepository? = null) {
    suspend fun export(open: () -> OutputStream) = withContext(Dispatchers.IO) {
        val snapshot = database.runInTransaction<JSONObject> {
            capture(database.openHelper.writableDatabase)
        }
        settings?.settings?.first()?.let { snapshot.put("settings", it.toBackupJson()) }
        val bytes = snapshot.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES) { "This backup exceeds Setly's 16 MB file limit." }
        open().use { it.write(bytes) }
    }

    internal suspend fun syncPayload(): ByteArray = withContext(Dispatchers.IO) {
        database.runInTransaction<ByteArray> { syncBytes(database.openHelper.writableDatabase) }
    }

    private fun syncBytes(db: SupportSQLiteDatabase): ByteArray =
        capture(db).toString().toByteArray(Charsets.UTF_8).also {
            require(it.size <= MAX_BYTES) { "This snapshot exceeds Setly's 16 MB file limit." }
        }

    private fun capture(db: SupportSQLiteDatabase): JSONObject {
        val data = JSONObject()
        for (table in tables) {
            val columns = columns(db, table)
            val rows = JSONArray()
            val projection = columns.joinToString(",") { quote(it.name) }
            db.query("SELECT $projection FROM ${quote(table)} ORDER BY $projection").use { cursor ->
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
        return JSONObject().put("format", FORMAT).put("version", FORMAT_VERSION)
            .put("schema", db.version).put("tables", data)
    }

    suspend fun inspect(open: () -> InputStream): PreparedWorkoutBackup =
        withContext(Dispatchers.IO) {
        val text = open().use(::readBackupText)
        val tokenizer = JSONTokener(text)
        val root = tokenizer.nextValue() as? JSONObject
        require(root != null && tokenizer.nextClean() == '\u0000' && root.optString("format") == FORMAT &&
            root.optInt("version") == FORMAT_VERSION) { "Choose a backup created by Setly." }

        val db = database.openHelper.writableDatabase
        val version = root.optInt("schema")
        require(version in 7..db.version) { "This backup was created with a different Setly database version." }
        val data = root.getJSONObject("tables")
        val expectedTables = tables.filterNot { table ->
            (version < 9 && table == "routine_targets") || (version < 10 && table == "exercise_goals") ||
                (version < 11 && table == "workout_timings") ||
                (version < 12 && table in setOf("workout_groups", "workout_group_members")) ||
                (version < 14 && table == "rep_max_favourites") ||
                (version < 16 && table in setOf("routine_groups", "routine_group_members")) ||
                (version < 17 && table == "routine_set_logs")
        }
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
                val values = if (version < 15 && table == "workout_groups") {
                    val missingColumns = if (version < 13) 3 else 1
                    require(row.length() == columns.size - missingColumns) { "Invalid row in $table." }
                    var sourceIndex = 0
                    columns.map { column ->
                        when (column.name) {
                            "colourArgb" -> null
                            "autoAdvance" -> if (version < 13) 0L else readValue(table, column, row.get(sourceIndex++))
                            "startRestTimer" -> if (version < 13) 1L else readValue(table, column, row.get(sourceIndex++))
                            else -> readValue(table, column, row.get(sourceIndex++))
                        }
                    }
                } else {
                    require(row.length() == columns.size) { "Invalid row in $table." }
                    columns.mapIndexed { field, column -> readValue(table, column, row.get(field)) }
                }
                if (table == "rep_max_favourites") {
                    val fields = columns.map { it.name }.zip(values).toMap()
                    require(runCatching {
                        RepMaxFavouriteEntity(fields["id"] as String, fields["name"] as String,
                            fields["exerciseIdsJson"] as String, fields["repCountsJson"] as String,
                            fields["isDefault"] == 1L, (fields["position"] as Long).toInt()).toDomain()
                    }.isSuccess) { "A rep-max favourite contains invalid filters." }
                }
                if (table == "workout_timings") {
                    val end = values[columns.indexOfFirst { it.name == "endMs" }] as Long?
                    val start = values[columns.indexOfFirst { it.name == "startMs" }] as Long
                    require(end == null || end >= start) { "A workout time ends before it starts." }
                }
                if (table == "exercise_goals") {
                    val fields = columns.map { it.name }.zip(values).toMap()
                    val startDate = (fields["startDate"] as String?)?.let(LocalDate::parse)
                    val targetDate = (fields["targetDate"] as String?)?.let(LocalDate::parse)
                    require(startDate == null || targetDate == null || startDate <= targetDate) {
                        "An exercise goal starts after its target date."
                    }
                    require(fields["metric"] != ExerciseGoalMetric.WEIGHT_AND_REPS.name ||
                        ((fields["minimumReps"] as Long?) ?: 0L) > 0) { "A weight and reps goal is missing its rep target." }
                }
                values
            }
        }
        val typeColumns = columns(db, "measurement_types")
        val typeId = typeColumns.indexOfFirst { it.name == "id" }
        require(snapshot.getValue("measurement_types").any { it[typeId] == "body-weight" }) {
            "The backup is missing the body weight measurement type."
        }
        val importedSettings = root.optJSONObject("settings")?.toBackupSettings()
        PreparedWorkoutBackup(db.version, snapshot, importedSettings)
    }

    suspend fun restorePreferences(snapshot: PreparedWorkoutBackup) {
        snapshot.appSettings?.let { imported ->
            settings?.update { current ->
                imported.copy(onboardingComplete = current.onboardingComplete, dismissedGuides = current.dismissedGuides)
            }
        }
    }

    suspend fun restore(snapshot: PreparedWorkoutBackup): Unit = withContext(Dispatchers.IO) {
        database.runInTransaction { restoreRows(database.openHelper.writableDatabase, snapshot) }
    }

    internal suspend fun restoreForSync(snapshot: PreparedWorkoutBackup, expectedDigest: String): Boolean =
        withContext(Dispatchers.IO) {
            database.runInTransaction<Boolean> {
                val db = database.openHelper.writableDatabase
                if (syncBytes(db).sha256() != expectedDigest) return@runInTransaction false
                restoreRows(db, snapshot)
                true
            }
        }

    private fun restoreRows(db: SupportSQLiteDatabase, snapshot: PreparedWorkoutBackup) {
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
                "date", "startDate", "targetDate" -> if (runCatching { LocalDate.parse(text).toString() }.getOrNull() != text) invalid()
                "type" -> if (ExerciseType.entries.none { it.name == text }) invalid()
                "metric" -> if (ExerciseGoalMetric.entries.none { it.name == text }) invalid()
                "direction" -> if (GoalDirection.entries.none { it.name == text }) invalid()
                "startMode" -> if (RoutineStartMode.entries.none { it != RoutineStartMode.TEMPLATE && it.name == text }) invalid()
                "id", "typeId", "exerciseId", "groupId", "routineId", "dayId", "routineExerciseId", "name", "category" ->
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
            if (field == "colourArgb" && number !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) invalid()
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
