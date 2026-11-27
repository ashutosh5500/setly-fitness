package com.setly.fitness.data

import android.database.sqlite.SQLiteDatabase
import com.setly.fitness.domain.FitNotesRoutine
import com.setly.fitness.domain.FitNotesRoutineDay
import com.setly.fitness.domain.FitNotesRoutineExercise
import com.setly.fitness.domain.FitNotesExerciseReference
import com.setly.fitness.domain.FitNotesRoutineGroup
import com.setly.fitness.domain.RoutineGroup
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.RoutineTarget
import java.util.UUID

private val routineTables = setOf("routine", "routinesection", "routinesectionexercise", "routinesectionexerciseset")

internal fun readFitNotesRoutines(db: SQLiteDatabase, tables: Set<String>, limit: Int): List<FitNotesRoutine> {
    if (!tables.containsAll(routineTables)) return emptyList()
    val routines = db.readHistory("SELECT _id, name, notes FROM Routine ORDER BY _id", "routine", limit) {
        Triple(it.getLong(0), it.getString(1).trim(), it.getString(2).orEmpty())
    }
    val days = db.readHistory(
        "SELECT _id, routine_id, name FROM RoutineSection ORDER BY sort_order, _id",
        "routine day", limit - routines.size
    ) { Triple(it.getLong(0), it.getLong(1), it.getString(2).trim()) }
    val entries = db.readHistory(
        """
        SELECT rse._id, rse.routine_section_id, rse.populate_sets_type, e.name, c.name, e.exercise_type_id
        FROM RoutineSectionExercise rse
        LEFT JOIN exercise e ON e._id = rse.exercise_id
        LEFT JOIN Category c ON c._id = e.category_id
        ORDER BY rse.sort_order, rse._id
        """.trimIndent(), "routine exercise", limit - routines.size - days.size
    ) {
        val id = it.getLong(0)
        val day = it.getLong(1)
        val mode = when (it.integer(2)) {
            0 -> RoutineStartMode.MANUAL
            1 -> RoutineStartMode.TARGETS
            2 -> RoutineStartMode.PREVIOUS
            else -> throw IllegalArgumentException()
        }
        val name = it.getString(3)?.trim().orEmpty()
        val category = it.getString(4)?.trim().orEmpty()
        require(name.isNotBlank() && category.isNotBlank())
        val type = fitNotesExerciseTypes.getOrNull(it.integer(5)) ?: throw IllegalArgumentException()
        Triple(id, day, FitNotesRoutineExercise(name, category, type, mode, emptyList()))
    }
    val types = entries.associate { (id, _, exercise) -> id to exercise.type }
    val targets = db.readHistory(
        """
        SELECT routine_section_exercise_id, metric_weight, reps, distance, unit, duration_seconds
        FROM RoutineSectionExerciseSet ORDER BY sort_order, _id
        """.trimIndent(), "routine target", limit - routines.size - days.size - entries.size
    ) {
        val parent = it.getLong(0)
        val fields = requireNotNull(types[parent]).fields
        val target = RoutineTarget(
            weightKg = if (LogField.WEIGHT in fields) it.decimal(1) else null,
            reps = if (LogField.REPS in fields) it.integer(2) else null,
            distanceKm = if (LogField.DISTANCE in fields) distanceKm(it.decimal(3), it.integer(4)) else null,
            seconds = if (LogField.TIME in fields) it.integer(5) else null
        )
        require(target.hasValidValues())
        parent to target
    }.groupBy({ it.first }, { it.second })

    val routinesById = routines.map { it.first }.toSet()
    val daysById = days.map { it.first }.toSet()
    require(days.all { it.second in routinesById } && entries.all { it.second in daysById }) {
        "The backup has a routine with a missing parent."
    }
    val groupsBySection = if (tables.containsAll(listOf("workoutgroup", "workoutgroupexercise"))) {
        readFitNotesRoutineGroups(db, limit - routines.size - days.size - entries.size - targets.values.sumOf { it.size })
    } else emptyMap()
    val daysByRoutine = days.groupBy { it.second }
    val exercisesByDay = entries.groupBy { it.second }
    return routines.map { (id, name, notes) ->
        require(name.isNotBlank()) { "A routine name is missing." }
        val sections = daysByRoutine[id].orEmpty().map { (dayId, _, dayName) ->
            require(dayName.isNotBlank()) { "A routine day name is missing." }
            FitNotesRoutineDay(dayName, exercisesByDay[dayId].orEmpty().map { (exerciseId, _, exercise) ->
                val rows = targets[exerciseId].orEmpty()
                require(rows.size <= 100) { "A routine exercise exceeds Setly's 100-set limit." }
                exercise.copy(targets = rows)
            })
        }
        val identity = listOf(id.toString(), name, notes, sections.toString()).joinToString("") { "${it.length}:$it" }
        val localId = UUID.nameUUIDFromBytes("fitnotes-routine:$identity".toByteArray(Charsets.UTF_8)).toString()
        val templateGroups = daysByRoutine[id].orEmpty().mapIndexedNotNull { index, (dayId, _, _) ->
            groupsBySection[dayId]?.let { index to it }
        }.toMap()
        FitNotesRoutine(localId, name, notes, sections, templateGroups)
    }
}

private fun readFitNotesRoutineGroups(db: SQLiteDatabase, limit: Int): Map<Long, List<FitNotesRoutineGroup>> {
    fun hasRoutineSection(table: String) = db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
        var found = false
        while (cursor.moveToNext()) if (cursor.getString(1) == "routine_section_id") found = true
        found
    }
    if (!hasRoutineSection("WorkoutGroup") || !hasRoutineSection("WorkoutGroupExercise")) return emptyMap()

    val rows = db.readHistory(
        """
        SELECT wg.routine_section_id, wg._id, wg.name, wg.auto_jump_enabled, wg.rest_timer_auto_start_enabled,
            wg.colour, e.name, c.name, e.exercise_type_id
        FROM WorkoutGroup wg
        JOIN WorkoutGroupExercise m ON m.workout_group_id = wg._id AND m.routine_section_id = wg.routine_section_id
        JOIN exercise e ON e._id = m.exercise_id JOIN Category c ON c._id = e.category_id
        WHERE wg.date = '' AND m.date = ''
        ORDER BY wg._id, m._id
        """.trimIndent(), "routine group member", limit
    ) { row ->
        val name = row.getString(2).trim()
        require(name.isNotBlank())
        val group = RoutineGroup(row.getLong(1).toString(), name, emptyList(),
            row.integer(3) == 1, row.integer(4) == 1, row.integer(5))
        val type = fitNotesExerciseTypes.getOrNull(row.integer(8)) ?: throw IllegalArgumentException()
        val exercise = FitNotesExerciseReference(row.getString(6).trim(), row.getString(7).trim(), type)
        Triple(row.getLong(0), group, exercise)
    }
    return rows.groupBy { it.first }.mapValues { (_, members) ->
        members.groupBy { it.second }.map { (group, rowsForGroup) ->
            FitNotesRoutineGroup(group, rowsForGroup.map { it.third })
        }
    }
}

internal fun RoutineTarget.hasValidValues(): Boolean =
    listOfNotNull(weightKg, distanceKm).all { it.isFinite() && it >= 0 } &&
        listOfNotNull(reps, seconds).all { it >= 0 }
