package com.setly.fitness.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.FitNotesBackupData
import com.setly.fitness.domain.FitNotesImportResult
import com.setly.fitness.domain.FitNotesMeasurement
import com.setly.fitness.domain.FitNotesRepMaxFavourite
import com.setly.fitness.domain.FitNotesRoutine
import com.setly.fitness.domain.FitNotesSet
import com.setly.fitness.domain.FitNotesWorkoutGroup
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.MeasurementExportRow
import com.setly.fitness.domain.MeasurementType
import com.setly.fitness.domain.RoutineExercise
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.RoutineTarget
import com.setly.fitness.domain.TrainingBreakdown
import com.setly.fitness.domain.WorkoutCopyDetails
import com.setly.fitness.domain.WorkoutExportRow
import com.setly.fitness.domain.WorkoutGroup
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.storedWeight
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

@Entity(tableName = "exercises", indices = [Index(value = ["name"], unique = true)])
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val type: String,
    val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false
)

@Entity(
    tableName = "workout_sets",
    foreignKeys = [ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("exerciseId"), Index("date")]
)
data class SetEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val date: String,
    val weightKg: Double?,
    val reps: Int?,
    val distanceKm: Double?,
    val durationSeconds: Int?,
    val note: String,
    val completed: Boolean,
    val createdAt: Long,
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val routinePlanned: Boolean = false
)

@Entity(tableName = "workout_comments")
data class WorkoutCommentEntity(
    @PrimaryKey val date: String,
    val comment: String
)

data class RepMaxRecordRow(val exerciseId: String, val reps: Int, val weightKg: Double, val date: String)

data class WorkoutCategoryRow(val date: String, val category: String)

data class DailyTrainingTotalsRow(
    val date: String, val sets: Long, val reps: Long, val volumeKg: Double, val durationSeconds: Double?
)

@Dao
interface WorkoutDao {
    @Query("DELETE FROM workout_sets")
    suspend fun deleteAllWorkoutSets()

    @Query("DELETE FROM workout_groups")
    suspend fun deleteAllWorkoutGroups()

    @Query("DELETE FROM workout_comments")
    suspend fun deleteAllWorkoutComments()

    @Query("DELETE FROM workout_timings")
    suspend fun deleteAllWorkoutTimings()

    @Transaction
    suspend fun deleteWorkoutHistory() {
        deleteAllWorkoutSets()
        deleteAllWorkoutGroups()
        deleteAllWorkoutComments()
        deleteAllWorkoutTimings()
    }

    @Query("""
        WITH best AS (
            SELECT sets.exerciseId, sets.reps, MAX(sets.weightKg) AS weightKg
            FROM workout_sets sets JOIN exercises ON exercises.id = sets.exerciseId
            WHERE sets.deleted = 0 AND sets.completed = 1 AND exercises.type = 'WEIGHT_REPS'
              AND sets.reps BETWEEN 1 AND :maxReps AND sets.weightKg >= 0
            GROUP BY sets.exerciseId, sets.reps
        )
        SELECT best.exerciseId, best.reps, best.weightKg, MIN(sets.date) AS date
        FROM best JOIN workout_sets sets ON sets.exerciseId = best.exerciseId
            AND sets.reps = best.reps AND sets.weightKg = best.weightKg
        WHERE sets.deleted = 0 AND sets.completed = 1
        GROUP BY best.exerciseId, best.reps, best.weightKg
        ORDER BY best.exerciseId, best.reps
    """)
    fun repMaxRecords(maxReps: Int): Flow<List<RepMaxRecordRow>>

    private suspend fun importFitNotesRepMaxFavourites(favourites: List<FitNotesRepMaxFavourite>): Int {
        if (favourites.isEmpty()) return 0
        val catalogue = exerciseSnapshot().groupBy { it.name.lowercase(Locale.ROOT) }.toMutableMap()
        var hasDefault = hasDefaultRepMaxFavourite()
        var position = nextRepMaxFavouritePosition()
        var imported = 0
        for ((favourite, exercises) in favourites) {
            val ids = exercises.map { resolveFitNotesExercise(it.name, it.category, it.type, catalogue).id }
            val row = RepMaxFavouriteEntity.from(
                favourite.copy(exerciseIds = ids, isDefault = favourite.isDefault && !hasDefault), position
            )
            if (insertRepMaxFavourite(row) != -1L) {
                hasDefault = hasDefault || row.isDefault
                position++
                imported++
            }
        }
        return imported
    }

    @Query("SELECT * FROM rep_max_favourites ORDER BY position, id")
    fun repMaxFavourites(): Flow<List<RepMaxFavouriteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM rep_max_favourites WHERE isDefault = 1)")
    suspend fun hasDefaultRepMaxFavourite(): Boolean

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM rep_max_favourites")
    suspend fun nextRepMaxFavouritePosition(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRepMaxFavourite(favourite: RepMaxFavouriteEntity): Long

    @Transaction
    suspend fun saveRepMaxFavourite(favourite: RepMaxFavouriteEntity) {
        val inserted = insertRepMaxFavourite(favourite.copy(position = nextRepMaxFavouritePosition(), isDefault = false))
        if (inserted != -1L && favourite.isDefault) setDefaultRepMaxFavourite(favourite.id)
    }

    @Query("UPDATE rep_max_favourites SET isDefault = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setDefaultRepMaxFavourite(id: String?)

    @Query("DELETE FROM rep_max_favourites WHERE id = :id")
    suspend fun deleteRepMaxFavourite(id: String)

    @Query("SELECT * FROM exercises")
    suspend fun exerciseSnapshot(): List<ExerciseEntity>

    @Query("SELECT id FROM workout_sets WHERE id IN (:ids)")
    suspend fun existingSetIds(ids: List<String>): List<String>

    @Transaction
    suspend fun importFitNotesBackup(data: FitNotesBackupData): FitNotesImportResult {
        val workouts = importFitNotesSets(data.sets)
        val measurements = importFitNotesMeasurements(data.measurements)
        val comments = data.workoutComments.map { (date, note) -> WorkoutCommentEntity(date.toString(), note) }
        val importedComments = if (comments.isEmpty()) 0 else insertWorkoutComments(comments).count { it != -1L }

        var importedGoals = 0
        if (data.measurementGoals.isNotEmpty()) {
            val types = measurementTypesSnapshot().toMutableList()
            for (goal in data.measurementGoals) {
                val type = resolveFitNotesMeasurementType(goal.name, goal.unit, types)
                val target = fitNotesMeasurementValue(type, goal.unit, goal.target)
                require(target.isFinite() && target > 0) { "An imported goal is outside the supported range." }
                if (insertMeasurementGoal(MeasurementGoalEntity(type.id, target, goal.direction.name)) != -1L) {
                    importedGoals++
                }
            }
        }
        val importedRoutines = importFitNotesRoutines(data.routines)
        var importedExerciseGoals = 0
        if (data.exerciseGoals.isNotEmpty()) {
            val catalogue = exerciseSnapshot().groupBy { it.name.lowercase(Locale.ROOT) }.toMutableMap()
            val firstPosition = nextGoalPosition()
            for (entry in data.exerciseGoals) {
                if (goalPosition(entry.goal.id) != null) continue
                val exercise = resolveFitNotesExercise(entry.name, entry.category, entry.type, catalogue)
                val goal = ExerciseGoalEntity.from(entry.goal.copy(exerciseId = exercise.id), firstPosition + importedExerciseGoals)
                if (insertExerciseGoal(goal) != -1L) importedExerciseGoals++
            }
        }
        val timings = data.workoutTimings.map(WorkoutTimingEntity::from)
        val importedTimings = if (timings.isEmpty()) 0 else insertWorkoutTimings(timings).count { it != -1L }
        val importedGroups = importFitNotesWorkoutGroups(data.workoutGroups)
        val importedFavourites = importFitNotesRepMaxFavourites(data.repMaxFavourites)
        return FitNotesImportResult(
            workouts.imported + measurements.imported + importedComments + importedGoals + importedRoutines + importedExerciseGoals + importedTimings + importedGroups + importedFavourites,
            workouts.skipped + measurements.skipped + comments.size - importedComments +
                data.measurementGoals.size - importedGoals + data.routines.size - importedRoutines +
                data.exerciseGoals.size - importedExerciseGoals + timings.size - importedTimings + data.workoutGroups.size - importedGroups + data.repMaxFavourites.size - importedFavourites
        )
    }

    @Transaction
    suspend fun importFitNotesSets(rows: List<FitNotesSet>): FitNotesImportResult {
        val existingIds = rows.map { it.set.id }.chunked(500).flatMap { existingSetIds(it) }.toHashSet()
        val catalogue = exerciseSnapshot().groupBy { it.name.lowercase(Locale.ROOT) }.toMutableMap()
        val exercisesByKey = mutableMapOf<Triple<String, String, ExerciseType>, ExerciseEntity>()
        val now = System.currentTimeMillis()
        val pending = rows.filterNot { it.set.id in existingIds }.mapIndexed { index, row ->
            val key = Triple(row.exerciseName, row.category, row.type)
            val exercise = exercisesByKey.getOrPut(key) {
                resolveFitNotesExercise(row.exerciseName, row.category, row.type, catalogue)
            }
            row.set.let { set ->
                SetEntity(
                    id = set.id,
                    exerciseId = exercise.id,
                    date = set.date.toString(),
                    weightKg = set.weightKg,
                    reps = set.reps,
                    distanceKm = set.distanceKm,
                    durationSeconds = set.durationSeconds,
                    note = set.note,
                    completed = set.completed,
                    createdAt = now + index,
                    updatedAt = now,
                    routinePlanned = set.routinePlanned
                )
            }
        }
        if (pending.isNotEmpty()) insertSets(pending)
        return FitNotesImportResult(pending.size, rows.size - pending.size)
    }

    private suspend fun resolveFitNotesExercise(
        sourceName: String, category: String, type: ExerciseType,
        catalogue: MutableMap<String, List<ExerciseEntity>>
    ): ExerciseEntity {
        var name = sourceName
        var suffix = 0
        while (true) {
            val normalized = name.lowercase(Locale.ROOT)
            val sameName = catalogue[normalized].orEmpty()
            val match = sameName.firstOrNull { it.category.equals(category, ignoreCase = true) && it.type == type.name }
            if (match != null) return match
            if (sameName.isEmpty()) {
                val exercise = ExerciseEntity(UUID.randomUUID().toString(), name, category, type.name)
                insertExercise(exercise)
                catalogue[normalized] = listOf(exercise)
                return exercise
            }
            suffix++
            name = if (suffix == 1) "$sourceName (FitNotes)" else "$sourceName (FitNotes $suffix)"
        }
    }

    private suspend fun importFitNotesRoutines(routines: List<FitNotesRoutine>): Int {
        if (routines.isEmpty()) return 0
        val catalogue = exerciseSnapshot().groupBy { it.name.lowercase(Locale.ROOT) }.toMutableMap()
        var imported = 0
        for (routine in routines) {
            if (insertRoutine(RoutineEntity(routine.id, routine.name, routine.notes)) == -1L) continue
            imported++
            routine.days.forEachIndexed { position, day ->
                val dayId = UUID.randomUUID().toString()
                upsertRoutineDay(RoutineDayEntity(dayId, routine.id, day.name, position))
                day.exercises.forEachIndexed { index, entry ->
                    val exercise = resolveFitNotesExercise(entry.name, entry.category, entry.type, catalogue)
                    val id = UUID.randomUUID().toString()
                    upsertRoutineExercise(RoutineExerciseEntity(
                        id, dayId, exercise.id, index, entry.targets.size,
                        null, null, null, null, entry.mode.name
                    ))
                    if (entry.targets.isNotEmpty()) insertRoutineTargets(entry.targets.mapIndexed { number, target ->
                        RoutineTargetEntity(id, number, target.weightKg, target.reps, target.distanceKm, target.seconds)
                    })
                }
                val groups = routine.groupsByDay[position].orEmpty()
                if (groups.isNotEmpty()) {
                    val available = routineExercises(dayId).map { it.exerciseId }.toSet()
                    val grouped = mutableSetOf<String>()
                    for ((group, references) in groups) {
                        val ids = references.map { resolveFitNotesExercise(it.name, it.category, it.type, catalogue).id }
                            .filter { it in available && grouped.add(it) }
                        if (ids.isNotEmpty()) saveRoutineGroup(
                            RoutineGroupEntity(UUID.randomUUID().toString(), dayId, group.name,
                                group.autoAdvance, group.startRestTimer, group.colourArgb), ids
                        )
                    }
                }
            }
        }
        return imported
    }

    @Query("""
        SELECT logs.date, exercises.name AS exercise, exercises.category, logs.weightKg, logs.reps,
            logs.distanceKm, logs.durationSeconds AS seconds, logs.completed, logs.note AS setNote,
            workout_comments.comment AS workoutComment, exercises.type AS exerciseType, logs.routinePlanned, logs.id AS setId
        FROM workout_sets AS logs
        JOIN exercises ON exercises.id = logs.exerciseId
        LEFT JOIN workout_comments ON workout_comments.date = logs.date
        WHERE logs.deleted = 0
        ORDER BY logs.date, logs.createdAt, logs.id
    """)
    suspend fun workoutExportRows(): List<WorkoutExportRow>

    @Query("""
        SELECT entries.date, entries.time, types.name, entries.value, types.unit, entries.comment
        FROM measurement_entries AS entries
        JOIN measurement_types AS types ON types.id = entries.typeId
        ORDER BY entries.date, entries.time, types.name, entries.id
    """)
    suspend fun measurementExportRows(): List<MeasurementExportRow>

    @Query("""
        SELECT logs.date, COUNT(*) AS sets, COALESCE(SUM(logs.reps), 0) AS reps,
            COALESCE(SUM(logs.weightKg * logs.reps), 0.0) AS volumeKg,
            (MAX(timing.endMs) - MAX(timing.startMs)) / 1000.0 AS durationSeconds
        FROM workout_sets AS logs
        JOIN exercises ON exercises.id = logs.exerciseId
        LEFT JOIN workout_timings AS timing ON timing.date = logs.date
        WHERE logs.deleted = 0 AND logs.completed = 1
            AND (:start IS NULL OR logs.date >= :start) AND logs.date <= :end
            AND (:category IS NULL OR exercises.category = :category)
            AND (:exerciseId IS NULL OR logs.exerciseId = :exerciseId)
        GROUP BY logs.date ORDER BY logs.date
    """)
    fun trainingTotals(start: String?, end: String, category: String?, exerciseId: String?): Flow<List<DailyTrainingTotalsRow>>

    @Query("""
        SELECT CASE WHEN :byExercise THEN exercises.name ELSE exercises.category END AS label,
            COUNT(DISTINCT logs.date) AS workouts, COUNT(*) AS sets, COALESCE(SUM(logs.reps), 0) AS reps,
            COALESCE(SUM(logs.weightKg * logs.reps), 0.0) AS volumeKg
        FROM workout_sets AS logs
        JOIN exercises ON exercises.id = logs.exerciseId
        WHERE logs.deleted = 0 AND logs.completed = 1
            AND (:start IS NULL OR logs.date >= :start) AND logs.date <= :end
            AND (:category IS NULL OR exercises.category = :category)
            AND (:exerciseId IS NULL OR logs.exerciseId = :exerciseId)
        GROUP BY CASE WHEN :byExercise THEN logs.exerciseId ELSE exercises.category END
        ORDER BY label COLLATE NOCASE
    """)
    fun trainingBreakdown(start: String?, end: String, category: String?, exerciseId: String?,
        byExercise: Boolean): Flow<List<TrainingBreakdown>>

    @Query("SELECT * FROM measurement_goals WHERE typeId = :typeId")
    fun measurementGoal(typeId: String): Flow<MeasurementGoalEntity?>

    @Upsert
    suspend fun saveMeasurementGoal(goal: MeasurementGoalEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMeasurementGoal(goal: MeasurementGoalEntity): Long

    @Query("DELETE FROM measurement_goals WHERE typeId = :typeId")
    suspend fun deleteMeasurementGoal(typeId: String)

    @Query("SELECT * FROM measurement_types")
    suspend fun measurementTypesSnapshot(): List<MeasurementTypeEntity>

    @Query("SELECT id FROM measurement_entries WHERE id IN (:ids)")
    suspend fun existingMeasurementIds(ids: List<String>): List<String>

    @Transaction
    suspend fun importFitNotesMeasurements(rows: List<FitNotesMeasurement>): FitNotesImportResult {
        val existingIds = rows.map { it.id }.chunked(500).flatMap { existingMeasurementIds(it) }.toHashSet()
        val types = measurementTypesSnapshot().toMutableList()
        var imported = 0
        for (row in rows) {
            if (!existingIds.add(row.id)) continue
            val type = resolveFitNotesMeasurementType(row.name, row.unit, types)
            val value = fitNotesMeasurementValue(type, row.unit, row.value)
            require(value.isFinite() && value > 0) { "An imported measurement is outside the supported range." }
            if (insertMeasurement(MeasurementEntryEntity(row.id, type.id, row.date.toString(), value, row.time, row.comment)) != -1L) {
                imported++
            }
        }
        return FitNotesImportResult(imported, rows.size - imported)
    }

    private suspend fun resolveFitNotesMeasurementType(
        name: String, unit: String, types: MutableList<MeasurementTypeEntity>
    ): MeasurementTypeEntity {
        val weightUnit = unit.lowercase(Locale.ROOT) in setOf("kg", "kgs", "lb", "lbs")
        if (weightUnit && name.replace(" ", "").equals("bodyweight", ignoreCase = true)) {
            return types.first { it.id == MeasurementType.BODY_WEIGHT_ID }
        }

        val qualifiedName = "$name ($unit)"
        val existing = types.firstOrNull { candidate ->
            (candidate.name.equals(name, ignoreCase = true) ||
                candidate.name.equals(qualifiedName, ignoreCase = true) ||
                candidate.name.startsWith("$qualifiedName ", ignoreCase = true)) &&
                candidate.unit.equals(unit, ignoreCase = true)
        }
        if (existing != null) return existing

        var availableName = name
        if (types.any { it.name.equals(name, ignoreCase = true) }) {
            availableName = qualifiedName
            var suffix = 2
            while (types.any { it.name.equals(availableName, ignoreCase = true) }) {
                availableName = "$qualifiedName $suffix"
                suffix++
            }
        }
        val type = MeasurementTypeEntity(UUID.randomUUID().toString(), availableName, unit)
        insertMeasurementType(type)
        types.add(type)
        return type
    }

    private fun fitNotesMeasurementValue(type: MeasurementTypeEntity, unit: String, value: Double): Double =
        if (type.id == MeasurementType.BODY_WEIGHT_ID && unit.lowercase(Locale.ROOT) in setOf("lb", "lbs")) {
            UnitSystem.IMPERIAL.storedWeight(value)
        } else {
            value
        }

    @Query("SELECT * FROM measurement_types ORDER BY id != 'body-weight', name COLLATE NOCASE, id")
    fun measurementTypes(): Flow<List<MeasurementTypeEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seedMeasurementType(type: MeasurementTypeEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM measurement_types WHERE name = :name COLLATE NOCASE)")
    suspend fun hasMeasurementType(name: String): Boolean

    @Insert
    suspend fun insertMeasurementType(type: MeasurementTypeEntity)

    @Transaction
    suspend fun addMeasurementType(type: MeasurementTypeEntity) {
        require(!hasMeasurementType(type.name)) { "A measurement with this name already exists." }
        insertMeasurementType(type)
    }

    @Query("SELECT EXISTS(SELECT 1 FROM measurement_types WHERE id != :id AND name = :name COLLATE NOCASE)")
    suspend fun hasOtherMeasurementType(id: String, name: String): Boolean

    @Query("UPDATE measurement_types SET name = :name WHERE id = :id AND id != 'body-weight'")
    suspend fun updateCustomMeasurementName(id: String, name: String): Int

    @Transaction
    suspend fun renameCustomMeasurement(id: String, name: String) {
        require(!hasOtherMeasurementType(id, name)) { "A measurement with this name already exists." }
        require(updateCustomMeasurementName(id, name) == 1) { "This measurement cannot be renamed." }
    }

    @Query("UPDATE measurement_types SET unit = :unit WHERE id = :id AND unit = :previousUnit AND id != 'body-weight'")
    suspend fun updateMeasurementUnit(id: String, previousUnit: String, unit: String): Int

    @Query("""
        SELECT EXISTS(SELECT 1 FROM measurement_entries WHERE typeId = :id
            AND NOT (value * :factor > 0 AND value * :factor <= :maximum))
        OR EXISTS(SELECT 1 FROM measurement_goals WHERE typeId = :id
            AND NOT (target * :factor > 0 AND target * :factor <= :maximum))
    """)
    suspend fun measurementConversionOutOfRange(id: String, factor: Double, maximum: Double): Boolean

    @Query("UPDATE measurement_entries SET value = value * :factor WHERE typeId = :id")
    suspend fun scaleMeasurementValues(id: String, factor: Double)

    @Query("UPDATE measurement_goals SET target = target * :factor WHERE typeId = :id")
    suspend fun scaleMeasurementGoal(id: String, factor: Double)

    @Transaction
    suspend fun changeMeasurementUnit(id: String, previousUnit: String, unit: String, factor: Double?) {
        require(updateMeasurementUnit(id, previousUnit, unit) == 1) { "This measurement unit is no longer editable." }
        if (factor != null) {
            require(!measurementConversionOutOfRange(id, factor, Double.MAX_VALUE)) {
                "The conversion factor would produce an unsupported measurement value."
            }
            scaleMeasurementValues(id, factor)
            scaleMeasurementGoal(id, factor)
        }
    }

    @Query("DELETE FROM measurement_entries WHERE typeId = :id")
    suspend fun deleteMeasurementsByType(id: String)

    @Query("DELETE FROM measurement_types WHERE id = :id AND id != 'body-weight'")
    suspend fun deleteCustomMeasurementType(id: String): Int

    @Transaction
    suspend fun removeCustomMeasurement(id: String) {
        require(id != "body-weight") { "Body weight cannot be removed." }
        deleteMeasurementsByType(id)
        require(deleteCustomMeasurementType(id) == 1) { "This measurement is no longer available." }
    }

    @Query("SELECT * FROM measurement_entries WHERE typeId = :typeId ORDER BY date DESC, time DESC, id")
    fun measurements(typeId: String): Flow<List<MeasurementEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMeasurement(entry: MeasurementEntryEntity): Long

    @Update
    suspend fun updateMeasurement(entry: MeasurementEntryEntity): Int

    @Query("DELETE FROM measurement_entries WHERE id = :id")
    suspend fun deleteMeasurement(id: String)

    @Transaction
    @Query("SELECT * FROM routines ORDER BY name COLLATE NOCASE, id")
    fun routines(): Flow<List<RoutineWithDays>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Query("UPDATE routines SET name = :name WHERE id = :id")
    suspend fun renameRoutine(id: String, name: String)

    @Transaction
    suspend fun saveRoutine(routine: RoutineEntity) {
        if (insertRoutine(routine) == -1L) renameRoutine(routine.id, routine.name)
    }

    @Query("UPDATE routines SET notes = :notes WHERE id = :id")
    suspend fun updateRoutineNotes(id: String, notes: String)

    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun routineById(id: String): RoutineEntity?

    @Transaction
    suspend fun duplicateRoutine(id: String, name: String): String {
        val source = requireNotNull(routineById(id)) { "This routine is no longer available." }
        val routineId = UUID.randomUUID().toString()
        check(insertRoutine(source.copy(id = routineId, name = name)) != -1L)
        routineDays(id).forEachIndexed { dayPosition, day ->
            val dayId = UUID.randomUUID().toString()
            upsertRoutineDay(day.copy(id = dayId, routineId = routineId, position = dayPosition))
            routineExercises(day.id).forEachIndexed { exercisePosition, entry ->
                val entryId = UUID.randomUUID().toString()
                upsertRoutineExercise(entry.copy(id = entryId, dayId = dayId, position = exercisePosition))
                val targets = routineTargets(entry.id).map { it.copy(routineExerciseId = entryId) }
                if (targets.isNotEmpty()) insertRoutineTargets(targets)
            }
            for (group in routineGroupSnapshot(day.id)) {
                val groupId = UUID.randomUUID().toString()
                upsertRoutineGroup(group.group.copy(id = groupId, dayId = dayId))
                val members = group.members.map { it.copy(groupId = groupId, dayId = dayId) }
                if (members.isNotEmpty()) insertRoutineGroupMembers(members)
            }
        }
        return routineId
    }

    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun deleteRoutine(id: String)

    @Query("SELECT * FROM routine_days WHERE routineId = :routineId ORDER BY position, id")
    suspend fun routineDays(routineId: String): List<RoutineDayEntity>

    @Upsert
    suspend fun upsertRoutineDay(day: RoutineDayEntity)

    @Transaction
    suspend fun saveRoutineDay(routineId: String, id: String, name: String) {
        val days = routineDays(routineId)
        val position = days.find { it.id == id }?.position ?: ((days.lastOrNull()?.position ?: -1) + 1)
        upsertRoutineDay(RoutineDayEntity(id, routineId, name, position))
    }

    @Query("DELETE FROM routine_days WHERE id = :id")
    suspend fun deleteRoutineDay(id: String)

    @Transaction
    suspend fun moveRoutineDay(routineId: String, id: String, direction: Int) {
        val days = routineDays(routineId)
        val index = days.indexOfFirst { it.id == id }
        if (index < 0) return
        val day = days[index]
        val neighbour = days.getOrNull(index + direction) ?: return
        upsertRoutineDay(day.copy(position = neighbour.position))
        upsertRoutineDay(neighbour.copy(position = day.position))
    }

    @Query("SELECT * FROM routine_exercises WHERE dayId = :dayId ORDER BY position, id")
    suspend fun routineExercises(dayId: String): List<RoutineExerciseEntity>

    @Upsert
    suspend fun upsertRoutineExercise(entry: RoutineExerciseEntity)

    @Query("SELECT * FROM routine_targets WHERE routineExerciseId = :entryId ORDER BY position")
    suspend fun routineTargets(entryId: String): List<RoutineTargetEntity>

    @Query("DELETE FROM routine_targets WHERE routineExerciseId = :entryId")
    suspend fun deleteRoutineTargets(entryId: String)

    @Insert
    suspend fun insertRoutineTargets(targets: List<RoutineTargetEntity>)

    @Transaction
    suspend fun saveRoutineExercise(dayId: String, entry: RoutineExercise) {
        val exercises = routineExercises(dayId)
        require(exercises.any { it.id == entry.id } || exercises.none { it.exerciseId == entry.exerciseId }) {
            "This exercise is already on the routine day."
        }
        val position = exercises.find { it.id == entry.id }?.position ?: ((exercises.lastOrNull()?.position ?: -1) + 1)
        val target = entry.target
        upsertRoutineExercise(RoutineExerciseEntity(entry.id, dayId, entry.exerciseId, position, entry.setCount,
            target.weightKg, target.reps, target.distanceKm, target.seconds, entry.startMode?.name))
        removeUnusedRoutineSetLogs(entry.id, entry.setCount)
        deleteRoutineTargets(entry.id)
        if (entry.setTargets.isNotEmpty()) insertRoutineTargets(entry.setTargets.mapIndexed { index, value ->
            RoutineTargetEntity(entry.id, index, value.weightKg, value.reps, value.distanceKm, value.seconds)
        })
    }

    @Query("SELECT * FROM routine_exercises WHERE id = :id")
    suspend fun routineExerciseById(id: String): RoutineExerciseEntity?

    @Query("DELETE FROM routine_exercises WHERE id = :id")
    suspend fun deleteRoutineExerciseRow(id: String)

    @Query("DELETE FROM routine_group_members WHERE dayId = :dayId AND exerciseId = :exerciseId")
    suspend fun deleteRoutineGroupMembership(dayId: String, exerciseId: String)

    @Query("""
        DELETE FROM routine_groups WHERE dayId = :dayId
          AND NOT EXISTS (SELECT 1 FROM routine_group_members WHERE groupId = routine_groups.id)
    """)
    suspend fun deleteEmptyRoutineGroups(dayId: String)

    @Transaction
    suspend fun deleteRoutineExercise(id: String) {
        val exercise = routineExerciseById(id) ?: return
        deleteRoutineExerciseRow(id)
        if (routineExercises(exercise.dayId).none { it.exerciseId == exercise.exerciseId }) {
            deleteRoutineGroupMembership(exercise.dayId, exercise.exerciseId)
            deleteEmptyRoutineGroups(exercise.dayId)
        }
    }

    @Transaction
    @Query("SELECT * FROM routine_groups WHERE dayId = :dayId ORDER BY name COLLATE NOCASE, id")
    suspend fun routineGroupSnapshot(dayId: String): List<RoutineGroupWithMembers>

    @Upsert
    suspend fun upsertRoutineGroup(group: RoutineGroupEntity)

    @Query("DELETE FROM routine_group_members WHERE groupId = :id")
    suspend fun deleteRoutineGroupMembers(id: String)

    @Insert
    suspend fun insertRoutineGroupMembers(members: List<RoutineGroupMemberEntity>)

    @Transaction
    suspend fun saveRoutineGroup(group: RoutineGroupEntity, exerciseIds: List<String>) {
        val available = routineExercises(group.dayId).map { it.exerciseId }.toSet()
        require(exerciseIds.all { it in available }) { "Select exercises from this routine day." }
        upsertRoutineGroup(group)
        deleteRoutineGroupMembers(group.id)
        insertRoutineGroupMembers(exerciseIds.mapIndexed { position, id ->
            RoutineGroupMemberEntity(group.dayId, id, group.id, position)
        })
    }

    @Query("DELETE FROM routine_groups WHERE id = :id")
    suspend fun deleteRoutineGroup(id: String)

    @Transaction
    suspend fun moveRoutineExercise(dayId: String, id: String, direction: Int) {
        val exercises = routineExercises(dayId)
        val index = exercises.indexOfFirst { it.id == id }
        if (index < 0) return
        val entry = exercises[index]
        val neighbour = exercises.getOrNull(index + direction) ?: return
        upsertRoutineExercise(entry.copy(position = neighbour.position))
        upsertRoutineExercise(neighbour.copy(position = entry.position))
    }

    @Query("SELECT * FROM routine_days WHERE id = :id")
    suspend fun routineDayById(id: String): RoutineDayEntity?

    @Transaction
    suspend fun moveExerciseToRoutineDay(id: String, destinationDayId: String) {
        val entry = requireNotNull(routineExerciseById(id)) { "This exercise is no longer on the routine." }
        val source = requireNotNull(routineDayById(entry.dayId))
        val destination = requireNotNull(routineDayById(destinationDayId)) { "This routine day is no longer available." }
        require(source.id != destination.id && source.routineId == destination.routineId) {
            "Choose a different day in this routine."
        }
        val entries = routineExercises(destination.id)
        require(entries.none { it.exerciseId == entry.exerciseId }) { "This exercise is already on that day." }
        upsertRoutineExercise(entry.copy(dayId = destination.id, position = (entries.lastOrNull()?.position ?: -1) + 1))
        if (routineExercises(source.id).none { it.exerciseId == entry.exerciseId }) {
            deleteRoutineGroupMembership(source.id, entry.exerciseId)
            deleteEmptyRoutineGroups(source.id)
        }
    }

    @Transaction
    suspend fun addRoutineExercisesFromWorkout(dayId: String, date: String): Int {
        requireNotNull(routineDayById(dayId)) { "This routine day is no longer available." }
        val used = routineExercises(dayId).map { it.exerciseId }.toSet()
        val logged = setsForCopy(date).filter { it.completed }.groupBy { it.exerciseId }
        var added = 0
        for ((exerciseId, sets) in logged) {
            if (exerciseId in used || exerciseById(exerciseId)?.archived != false) continue
            saveRoutineExercise(dayId, RoutineExercise(UUID.randomUUID().toString(), exerciseId,
                sets.size.coerceAtMost(100), RoutineTarget(), startMode = RoutineStartMode.PREVIOUS))
            added++
        }
        return added
    }

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun exerciseById(id: String): ExerciseEntity?

    @Query("""
        SELECT * FROM workout_sets WHERE exerciseId = :exerciseId AND completed = 1 AND deleted = 0
          AND date = (SELECT MAX(date) FROM workout_sets WHERE exerciseId = :exerciseId
              AND date < :date AND completed = 1 AND deleted = 0)
        ORDER BY createdAt, id
    """)
    suspend fun previousCompletedSets(exerciseId: String, date: String): List<SetEntity>

    @Query("""
        SELECT s.* FROM routine_set_logs AS link
        JOIN workout_sets AS s ON s.id = link.workoutSetId
        WHERE link.routineExerciseId = :entryId AND link.position = :position
          AND s.exerciseId = :exerciseId AND s.completed = 1 AND s.deleted = 0
        ORDER BY s.date DESC, s.createdAt DESC, s.id DESC LIMIT 1
    """)
    suspend fun lastRoutineSet(entryId: String, position: Int, exerciseId: String): SetEntity?

    @Insert
    suspend fun insertRoutineSetLogs(links: List<RoutineSetLogEntity>)

    @Query("DELETE FROM routine_set_logs WHERE routineExerciseId = :entryId AND position >= :count")
    suspend fun removeUnusedRoutineSetLogs(entryId: String, count: Int)

    @Transaction
    suspend fun startRoutineDay(dayId: String, date: String, mode: RoutineStartMode): String {
        val entries = routineExercises(dayId)
        require(entries.isNotEmpty()) { "Add exercises before starting this routine day." }
        val plannedSets = mutableListOf<SetEntity>()
        val routineSetLogs = mutableListOf<RoutineSetLogEntity>()
        val now = System.currentTimeMillis()
        for (entry in entries) {
            val exercise = exerciseById(entry.exerciseId)
            require(exercise != null && !exercise.archived) {
                "Restore or remove hidden exercises before starting this routine day."
            }
            val useTemplate = mode == RoutineStartMode.TEMPLATE && entry.startMode != null
            val entryMode = if (useTemplate) RoutineStartMode.valueOf(checkNotNull(entry.startMode))
                else if (mode == RoutineStartMode.TEMPLATE) RoutineStartMode.TARGETS else mode
            if (entryMode == RoutineStartMode.MANUAL && !useTemplate) continue
            val fields = ExerciseType.valueOf(exercise.type).fields
            val previous = if (entryMode == RoutineStartMode.PREVIOUS || !useTemplate)
                previousCompletedSets(entry.exerciseId, date) else emptyList()
            val targets = if (entryMode == RoutineStartMode.TARGETS) routineTargets(entry.id) else emptyList()
            val count = when {
                entryMode == RoutineStartMode.MANUAL -> 1
                useTemplate && entryMode == RoutineStartMode.PREVIOUS -> previous.size.coerceAtLeast(1)
                else -> entry.setCount
            }
            repeat(count) { index ->
                val predefined = entryMode == RoutineStartMode.TARGETS
                val target = if (entryMode == RoutineStartMode.TARGETS) {
                    targets.getOrNull(index)?.let { RoutineTarget(it.weightKg, it.reps, it.distanceKm, it.seconds) }
                        ?: RoutineTarget(entry.weightKg, entry.reps, entry.distanceKm, entry.seconds)
                } else RoutineTarget()
                val linked = if (predefined) lastRoutineSet(entry.id, index, entry.exerciseId) else null
                val prior = linked ?: previous.getOrNull(index) ?: previous.lastOrNull()
                val setId = UUID.randomUUID().toString()
                if (predefined) routineSetLogs += RoutineSetLogEntity(setId, entry.id, index)
                plannedSets += SetEntity(
                    id = setId,
                    exerciseId = entry.exerciseId,
                    date = date,
                    weightKg = if (LogField.WEIGHT in fields) target.weightKg?.takeUnless { it == 0.0 && linked?.weightKg != null } ?: prior?.weightKg else null,
                    reps = if (LogField.REPS in fields) target.reps?.takeUnless { it == 0 && linked?.reps != null } ?: prior?.reps else null,
                    distanceKm = if (LogField.DISTANCE in fields) target.distanceKm?.takeUnless { it == 0.0 && linked?.distanceKm != null } ?: prior?.distanceKm else null,
                    durationSeconds = if (LogField.TIME in fields) target.seconds?.takeUnless { it == 0 && linked?.durationSeconds != null } ?: prior?.durationSeconds else null,
                    note = "",
                    completed = false,
                    createdAt = now + plannedSets.size,
                    routinePlanned = true
                )
            }
        }
        if (plannedSets.isNotEmpty()) insertSets(plannedSets)
        if (routineSetLogs.isNotEmpty()) insertRoutineSetLogs(routineSetLogs)
        val dateValue = LocalDate.parse(date)
        val groups = routineGroupSnapshot(dayId).map { it.toDomain().forWorkout(dateValue) }
        val available = entries.map { it.exerciseId }.toSet()
        addWorkoutGroups(date, groups.map { it.copy(exerciseIds = it.exerciseIds.filter { id -> id in available }) })
        val firstExercise = entries.first().exerciseId
        return groups.firstOrNull { firstExercise in it.exerciseIds }?.exerciseIds?.firstOrNull() ?: firstExercise
    }

    @Transaction
    @Query("SELECT * FROM workout_groups WHERE date = :date ORDER BY name COLLATE NOCASE, id")
    fun workoutGroups(date: String): Flow<List<WorkoutGroupWithMembers>>

    @Transaction
    @Query("SELECT * FROM workout_groups WHERE date = :date ORDER BY name COLLATE NOCASE, id")
    suspend fun workoutGroupSnapshot(date: String): List<WorkoutGroupWithMembers>

    @Query("DELETE FROM workout_group_members WHERE groupId = :groupId AND exerciseId IN (:exerciseIds)")
    suspend fun deleteTransferredGroupMembers(groupId: String, exerciseIds: List<String>)

    @Query("SELECT exerciseId FROM workout_group_members WHERE date = :date")
    suspend fun groupedExercisesOn(date: String): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWorkoutGroup(group: WorkoutGroupEntity): Long

    private suspend fun importFitNotesWorkoutGroups(groups: List<FitNotesWorkoutGroup>): Int {
        if (groups.isEmpty()) return 0
        val catalogue = exerciseSnapshot().groupBy { it.name.lowercase(Locale.ROOT) }.toMutableMap()
        val groupedByDay = mutableMapOf<String, MutableSet<String>>()
        var imported = 0
        for ((group, entries) in groups) {
            val date = group.date.toString()
            val alreadyGrouped = groupedByDay.getOrPut(date) { groupedExercisesOn(date).toMutableSet() }
            val exercises = entries.map { resolveFitNotesExercise(it.name, it.category, it.type, catalogue).id }.distinct()
            if (exercises.isEmpty() || exercises.any { it in alreadyGrouped }) continue
            val row = WorkoutGroupEntity(group.id, date, group.name, group.autoAdvance, group.startRestTimer, group.colourArgb)
            if (insertWorkoutGroup(row) == -1L) continue
            insertWorkoutGroupMembers(exercises.mapIndexed { position, id ->
                WorkoutGroupMemberEntity(date, id, group.id, position)
            })
            alreadyGrouped.addAll(exercises)
            imported++
        }
        return imported
    }

    @Upsert
    suspend fun upsertWorkoutGroup(group: WorkoutGroupEntity)

    @Query("SELECT exerciseId FROM workout_group_members WHERE groupId = :id AND date = :date")
    suspend fun existingGroupExercises(id: String, date: String): List<String>

    @Query("DELETE FROM workout_group_members WHERE groupId = :id")
    suspend fun deleteWorkoutGroupMembers(id: String)

    @Insert
    suspend fun insertWorkoutGroupMembers(members: List<WorkoutGroupMemberEntity>)

    @Transaction
    suspend fun saveWorkoutGroup(group: WorkoutGroupEntity, members: List<WorkoutGroupMemberEntity>) {
        val exerciseIds = setsForCopy(group.date).map { it.exerciseId }.toSet() +
            existingGroupExercises(group.id, group.date)
        require(members.all { it.exerciseId in exerciseIds }) { "Select exercises in this workout." }
        upsertWorkoutGroup(group)
        deleteWorkoutGroupMembers(group.id)
        insertWorkoutGroupMembers(members)
    }

    @Query("DELETE FROM workout_groups WHERE id = :id")
    suspend fun deleteWorkoutGroup(id: String)

    @Query("SELECT * FROM workout_timings WHERE date = :date")
    fun workoutTiming(date: String): Flow<WorkoutTimingEntity?>

    @Query("SELECT * FROM workout_timings WHERE date = :date")
    suspend fun storedWorkoutTiming(date: String): WorkoutTimingEntity?

    @Query("SELECT * FROM workout_timings WHERE endMs IS NULL ORDER BY startMs LIMIT 1")
    fun observeRunningWorkoutTimer(): Flow<WorkoutTimingEntity?>

    @Query("SELECT date FROM workout_timings WHERE endMs IS NULL ORDER BY startMs LIMIT 1")
    suspend fun runningWorkoutDate(): String?

    @Query("SELECT EXISTS(SELECT 1 FROM workout_timings WHERE date = :date)")
    suspend fun hasWorkoutTiming(date: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWorkoutTimings(timings: List<WorkoutTimingEntity>): List<Long>

    @Transaction
    suspend fun startWorkoutTimer(timing: WorkoutTimingEntity) {
        val runningDay = runningWorkoutDate()
        require(runningDay == null) { "Stop the workout timer for $runningDay first." }
        require(insertWorkoutTimings(listOf(timing)).single() != -1L) { "This workout already has a recorded time." }
    }

    @Query("UPDATE workout_timings SET endMs = MAX(startMs, :nowMs) WHERE date = :date AND endMs IS NULL")
    suspend fun stopWorkoutTimer(date: String, nowMs: Long): Int

    @Upsert
    suspend fun saveWorkoutTiming(timing: WorkoutTimingEntity)

    @Query("DELETE FROM workout_timings WHERE date = :date")
    suspend fun deleteWorkoutTiming(date: String)

    @Query("SELECT comment FROM workout_comments WHERE date = :date")
    fun workoutComment(date: String): Flow<String?>

    @Query("SELECT comment FROM workout_comments WHERE date = :date")
    suspend fun storedWorkoutComment(date: String): String?

    @Upsert
    suspend fun saveWorkoutComment(comment: WorkoutCommentEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWorkoutComments(comments: List<WorkoutCommentEntity>): List<Long>

    @Query("DELETE FROM workout_comments WHERE date = :date")
    suspend fun deleteWorkoutComment(date: String)

    @Query("SELECT * FROM exercises ORDER BY category COLLATE NOCASE, name COLLATE NOCASE")
    fun exercises(): Flow<List<ExerciseEntity>>

    @Query("""
        SELECT DISTINCT sets.date, exercises.category FROM workout_sets AS sets
        JOIN exercises ON exercises.id = sets.exerciseId
        WHERE sets.deleted = 0
          AND (:category IS NULL OR exercises.category = :category)
          AND (:exerciseId IS NULL OR sets.exerciseId = :exerciseId)
        ORDER BY sets.date, exercises.category COLLATE NOCASE
    """)
    fun workoutCategories(category: String?, exerciseId: String?): Flow<List<WorkoutCategoryRow>>

    @Query("SELECT * FROM workout_sets WHERE date = :date AND deleted = 0 ORDER BY createdAt, id")
    fun sets(date: String): Flow<List<SetEntity>>

    @Query("SELECT * FROM workout_sets WHERE exerciseId = :id AND deleted = 0 ORDER BY date, createdAt, id")
    fun history(id: String): Flow<List<SetEntity>>

    @Query("SELECT * FROM workout_sets WHERE date = :date AND deleted = 0 ORDER BY createdAt, id")
    suspend fun setsForCopy(date: String): List<SetEntity>

    @Insert
    suspend fun insertSets(sets: List<SetEntity>)

    @Transaction
    suspend fun copyWorkout(source: String, destination: String, selectedIds: Set<String>?,
        settings: AppSettings = AppSettings(), includeTime: Boolean = false,
        details: WorkoutCopyDetails = WorkoutCopyDetails()): Int {
        require(source != destination)
        val now = System.currentTimeMillis()
        val sourceSets = setsForCopy(source).filter { selectedIds == null || it.id in selectedIds }
        val copies = sourceSets.mapIndexed { index, set ->
            set.copy(
                id = java.util.UUID.randomUUID().toString(),
                date = destination,
                completed = false,
                note = if (details.setNotes) set.note else "",
                createdAt = now + index,
                routinePlanned = false,
                updatedAt = now
            )
        }
        if (copies.isNotEmpty()) {
            insertSets(copies)
            if (details.groups) transferWorkoutGroups(source, destination, copies.map { it.exerciseId }.toSet())
            if (details.workoutComment) transferWorkoutComment(source, destination, moving = false)
            if (includeTime) transferWorkoutTiming(source, destination, moving = false)
            reconcileWorkoutTimer(destination, copies.map { it.id }.toSet(), settings, allowStop = false)
        }
        return copies.size
    }

    @Query("""
        UPDATE workout_sets SET date = :destination, updatedAt = :now
        WHERE date = :source AND id IN (:ids) AND deleted = 0
    """)
    suspend fun moveSets(source: String, destination: String, ids: List<String>, now: Long): Int

    @Transaction
    suspend fun moveWorkout(source: String, destination: String, selectedIds: Set<String>, includeTime: Boolean = false, includeComment: Boolean = false): Int {
        require(source != destination)
        val sets = setsForCopy(source).filter { it.id in selectedIds }
        if (sets.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val moved = sets.map { it.id }.chunked(500).sumOf { moveSets(source, destination, it, now) }
        val exerciseIds = sets.map { it.exerciseId }.toSet()
        val remaining = setsForCopy(source).map { it.exerciseId }.toSet()
        transferWorkoutGroups(source, destination, exerciseIds, removeFromSource = exerciseIds - remaining)
        if (includeComment && moved > 0) transferWorkoutComment(source, destination, moving = true)
        if (includeTime && moved > 0) transferWorkoutTiming(source, destination, moving = true)
        return moved
    }

    private suspend fun transferWorkoutComment(source: String, destination: String, moving: Boolean) {
        val comment = storedWorkoutComment(source)?.takeIf { it.isNotBlank() } ?: return
        val existing = storedWorkoutComment(destination)
        val combined = when {
            existing.isNullOrBlank() -> comment
            existing == comment -> existing
            else -> "$existing\n\n$comment"
        }
        saveWorkoutComment(WorkoutCommentEntity(destination, combined))
        if (moving) deleteWorkoutComment(source)
    }

    private suspend fun transferWorkoutTiming(source: String, destination: String, moving: Boolean) {
        val timing = storedWorkoutTiming(source) ?: return
        val end = timing.endMs ?: return
        val existing = storedWorkoutTiming(destination)
        if (existing != null && existing.endMs == null) return

        val days = ChronoUnit.DAYS.between(LocalDate.parse(source), LocalDate.parse(destination))
        val shiftMs = TimeUnit.DAYS.toMillis(days)
        saveWorkoutTiming(WorkoutTimingEntity(destination, timing.startMs + shiftMs, end + shiftMs))
        if (moving) deleteWorkoutTiming(source)
    }

    private suspend fun transferWorkoutGroups(
        source: String,
        destination: String,
        exerciseIds: Set<String>,
        removeFromSource: Set<String> = emptySet()
    ) {
        val sourceGroups = workoutGroupSnapshot(source)
        val copied = sourceGroups.map { sourceGroup ->
            val group = sourceGroup.toDomain()
            group.copy(exerciseIds = group.exerciseIds.filter { it in exerciseIds })
        }
        addWorkoutGroups(destination, copied)
        for ((group, members) in sourceGroups) {
            val removed = members.map { it.exerciseId }.filter { it in removeFromSource }
            if (removed.isNotEmpty()) {
                if (removed.size == members.size) deleteWorkoutGroup(group.id)
                else removed.chunked(500).forEach { deleteTransferredGroupMembers(group.id, it) }
            }
        }
    }

    private suspend fun addWorkoutGroups(destination: String, groups: List<WorkoutGroup>) {
        if (groups.none { it.exerciseIds.isNotEmpty() }) return
        val destinationGroups = workoutGroupSnapshot(destination).groupBy { it.group.name to it.group.colourArgb }.toMutableMap()
        val groupedIds = destinationGroups.values.flatten().flatMap { it.members }.map { it.exerciseId }.toMutableSet()
        for (group in groups) {
            val candidates = group.exerciseIds.filter { it !in groupedIds }
            if (candidates.isNotEmpty()) {
                val groupKey = group.name to group.colourArgb
                val matching = destinationGroups[groupKey]?.firstOrNull()
                val target = matching?.group ?: WorkoutGroupEntity(
                    UUID.randomUUID().toString(), destination, group.name, group.autoAdvance, group.startRestTimer, group.colourArgb
                )
                if (matching == null) upsertWorkoutGroup(target)
                val firstPosition = (matching?.members?.maxOfOrNull { it.position } ?: -1) + 1
                val added = candidates.mapIndexed { offset, id ->
                    WorkoutGroupMemberEntity(destination, id, target.id, firstPosition + offset)
                }
                insertWorkoutGroupMembers(added)
                groupedIds.addAll(added.map { it.exerciseId })
                val updated = WorkoutGroupWithMembers(target, matching?.members.orEmpty() + added)
                destinationGroups[groupKey] = listOf(updated) + destinationGroups[groupKey].orEmpty()
                    .filterNot { it.group.id == target.id }
            }
        }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seed(exercises: List<ExerciseEntity>)

    @Insert
    suspend fun insertExercise(exercise: ExerciseEntity)

    @Query("UPDATE exercises SET name = :name, category = :category, updatedAt = :now WHERE id = :id")
    suspend fun updateExerciseDetails(id: String, name: String, category: String, now: Long): Int

    @Query("UPDATE exercises SET category = :destination, updatedAt = :now WHERE category = :source")
    suspend fun renameExerciseCategory(source: String, destination: String, now: Long): Int

    @Query("UPDATE exercises SET archived = :archived, updatedAt = :now WHERE id = :id")
    suspend fun setExerciseArchived(id: String, archived: Boolean, now: Long)

    @Upsert
    suspend fun saveSet(set: SetEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM workout_sets WHERE id = :id AND date = :date AND deleted = 0 AND completed = 0)")
    suspend fun isIncompleteSet(id: String, date: String): Boolean

    @Transaction
    suspend fun saveSetWithTimer(set: SetEntity, settings: AppSettings) {
        val completingSet = set.completed && settings.showCompletedSets && settings.workoutTimerAutoStop &&
            isIncompleteSet(set.id, set.date)
        saveSet(set)
        if (set.completed) reconcileWorkoutTimer(set.date, setOf(set.id), settings, allowStop = completingSet)
    }

    private suspend fun reconcileWorkoutTimer(date: String, savedIds: Set<String>, settings: AppSettings, allowStop: Boolean) {
        val autoStop = allowStop && settings.showCompletedSets && settings.workoutTimerAutoStop
        if ((!settings.workoutTimerAutoStart && !autoStop) || date != LocalDate.now().toString()) return
        val runningDate = runningWorkoutDate()
        if (runningDate == null && settings.workoutTimerAutoStart && !hasWorkoutTiming(date)) {
            val eligibleSets = setsForCopy(date).filter { it.completed || (!settings.showCompletedSets && !it.routinePlanned) }
            if (eligibleSets.map { it.id }.toSet() == savedIds) {
                insertWorkoutTimings(listOf(WorkoutTimingEntity(date, System.currentTimeMillis(), null)))
            }
        } else if (runningDate == date && autoStop && setsForCopy(date).all { it.completed }) {
            stopWorkoutTimer(date, System.currentTimeMillis())
        }
    }

    @Query("""
        UPDATE workout_sets SET exerciseId = :replacementId, updatedAt = :now
        WHERE date = :date AND exerciseId = :exerciseId AND deleted = 0
          AND :exerciseId != :replacementId
          AND (SELECT type FROM exercises WHERE id = :exerciseId) =
              (SELECT type FROM exercises WHERE id = :replacementId)
    """)
    suspend fun replaceWorkoutExercise(date: String, exerciseId: String, replacementId: String, now: Long): Int

    @Query("""
        UPDATE workout_sets SET deleted = 1, updatedAt = :now
        WHERE date = :date AND exerciseId = :exerciseId AND deleted = 0
    """)
    suspend fun removeWorkoutExercise(date: String, exerciseId: String, now: Long)

    @Query("SELECT * FROM exercise_goals ORDER BY position, id")
    fun exerciseGoals(): Flow<List<ExerciseGoalEntity>>

    @Query("""
        SELECT * FROM workout_sets AS sets
        WHERE completed = 1 AND deleted = 0
          AND EXISTS (SELECT 1 FROM exercise_goals AS goals WHERE goals.exerciseId = sets.exerciseId)
    """)
    fun exerciseGoalHistory(): Flow<List<SetEntity>>

    @Query("SELECT position FROM exercise_goals WHERE id = :id")
    suspend fun goalPosition(id: String): Int?

    @Query("UPDATE exercise_goals SET position = :position WHERE id = :id")
    suspend fun setGoalPosition(id: String, position: Int)

    @Transaction
    suspend fun swapExerciseGoals(id: String, otherId: String) {
        val position = goalPosition(id) ?: return
        val otherPosition = goalPosition(otherId) ?: return
        setGoalPosition(id, otherPosition)
        setGoalPosition(otherId, position)
    }

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM exercise_goals")
    suspend fun nextGoalPosition(): Int

    @Upsert
    suspend fun upsertExerciseGoal(goal: ExerciseGoalEntity)

    @Transaction
    suspend fun saveExerciseGoal(goal: ExerciseGoalEntity) {
        upsertExerciseGoal(goal.copy(position = goalPosition(goal.id) ?: nextGoalPosition()))
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExerciseGoal(goal: ExerciseGoalEntity): Long

    @Query("DELETE FROM exercise_goals WHERE id = :id")
    suspend fun deleteExerciseGoal(id: String)

    @Query("UPDATE workout_sets SET deleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun deleteSet(id: String, now: Long)
}

@Database(entities = [ExerciseEntity::class, SetEntity::class, WorkoutCommentEntity::class,
        RoutineEntity::class, RoutineDayEntity::class, RoutineExerciseEntity::class, RoutineTargetEntity::class,
        MeasurementTypeEntity::class, MeasurementEntryEntity::class, MeasurementGoalEntity::class, ExerciseGoalEntity::class, WorkoutTimingEntity::class,
        WorkoutGroupEntity::class, WorkoutGroupMemberEntity::class, RepMaxFavouriteEntity::class, RoutineGroupEntity::class, RoutineGroupMemberEntity::class, RoutineSetLogEntity::class],
    version = 17, exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12), AutoMigration(from = 12, to = 13), AutoMigration(from = 13, to = 14), AutoMigration(from = 14, to = 15), AutoMigration(from = 15, to = 16), AutoMigration(from = 16, to = 17)])
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
}
