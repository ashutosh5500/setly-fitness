package com.setly.fitness.data

import androidx.room.*
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.FitNotesSet
import com.setly.fitness.domain.FitNotesBackupData
import com.setly.fitness.domain.FitNotesRoutine
import com.setly.fitness.domain.FitNotesMeasurement
import com.setly.fitness.domain.MeasurementType
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.storedWeight
import com.setly.fitness.domain.FitNotesImportResult
import java.util.Locale
import java.util.UUID
import com.setly.fitness.domain.WorkoutExportRow
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.RoutineExercise
import com.setly.fitness.domain.RoutineStartMode
import com.setly.fitness.domain.RoutineTarget
import kotlinx.coroutines.flow.Flow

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

data class DailyTrainingTotalsRow(val date: String, val sets: Long, val reps: Long, val volumeKg: Double)

@Dao
interface WorkoutDao {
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
        return FitNotesImportResult(
            workouts.imported + measurements.imported + importedComments + importedGoals + importedRoutines,
            workouts.skipped + measurements.skipped + comments.size - importedComments +
                data.measurementGoals.size - importedGoals + data.routines.size - importedRoutines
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
            }
        }
        return imported
    }

    @Query("""
        SELECT logs.date, exercises.name AS exercise, exercises.category, logs.weightKg, logs.reps,
            logs.distanceKm, logs.durationSeconds AS seconds, logs.completed, logs.note AS setNote,
            workout_comments.comment AS workoutComment
        FROM workout_sets AS logs
        JOIN exercises ON exercises.id = logs.exerciseId
        LEFT JOIN workout_comments ON workout_comments.date = logs.date
        WHERE logs.deleted = 0
        ORDER BY logs.date, logs.createdAt, logs.id
    """)
    suspend fun workoutExportRows(): List<WorkoutExportRow>

    @Query("""
        SELECT logs.date, COUNT(*) AS sets, COALESCE(SUM(logs.reps), 0) AS reps,
            COALESCE(SUM(logs.weightKg * logs.reps), 0.0) AS volumeKg
        FROM workout_sets AS logs
        JOIN exercises ON exercises.id = logs.exerciseId
        WHERE logs.deleted = 0 AND logs.completed = 1
            AND (:start IS NULL OR logs.date >= :start) AND logs.date <= :end
            AND (:category IS NULL OR exercises.category = :category)
            AND (:exerciseId IS NULL OR logs.exerciseId = :exerciseId)
        GROUP BY logs.date ORDER BY logs.date
    """)
    fun trainingTotals(start: String?, end: String, category: String?, exerciseId: String?): Flow<List<DailyTrainingTotalsRow>>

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
        deleteRoutineTargets(entry.id)
        if (entry.setTargets.isNotEmpty()) insertRoutineTargets(entry.setTargets.mapIndexed { index, value ->
            RoutineTargetEntity(entry.id, index, value.weightKg, value.reps, value.distanceKm, value.seconds)
        })
    }

    @Query("DELETE FROM routine_exercises WHERE id = :id")
    suspend fun deleteRoutineExercise(id: String)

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

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun exerciseById(id: String): ExerciseEntity?

    @Query("""
        SELECT * FROM workout_sets WHERE exerciseId = :exerciseId AND completed = 1 AND deleted = 0
          AND date = (SELECT MAX(date) FROM workout_sets WHERE exerciseId = :exerciseId
              AND date < :date AND completed = 1 AND deleted = 0)
        ORDER BY createdAt, id
    """)
    suspend fun previousCompletedSets(exerciseId: String, date: String): List<SetEntity>

    @Transaction
    suspend fun startRoutineDay(dayId: String, date: String, mode: RoutineStartMode): String {
        val entries = routineExercises(dayId)
        require(entries.isNotEmpty()) { "Add exercises before starting this routine day." }
        val plannedSets = mutableListOf<SetEntity>()
        val now = System.currentTimeMillis()
        for (entry in entries) {
            val exercise = exerciseById(entry.exerciseId)
            require(exercise != null && !exercise.archived) {
                "Restore or remove hidden exercises before starting this routine day."
            }
            val useTemplate = mode == RoutineStartMode.TEMPLATE && entry.startMode != null
            val entryMode = if (useTemplate) RoutineStartMode.valueOf(checkNotNull(entry.startMode))
                else if (mode == RoutineStartMode.TEMPLATE) RoutineStartMode.TARGETS else mode
            if (entryMode == RoutineStartMode.MANUAL) continue
            val fields = ExerciseType.valueOf(exercise.type).fields
            val usePrevious = !useTemplate || entryMode == RoutineStartMode.PREVIOUS
            val previous = if (usePrevious) previousCompletedSets(entry.exerciseId, date) else emptyList()
            val targets = if (entryMode == RoutineStartMode.TARGETS) routineTargets(entry.id) else emptyList()
            val count = if (useTemplate && entryMode == RoutineStartMode.PREVIOUS) previous.size else entry.setCount
            repeat(count) { index ->
                val prior = previous.getOrNull(index) ?: previous.lastOrNull()
                val target = if (entryMode == RoutineStartMode.TARGETS) {
                    targets.getOrNull(index)?.let { RoutineTarget(it.weightKg, it.reps, it.distanceKm, it.seconds) }
                        ?: RoutineTarget(entry.weightKg, entry.reps, entry.distanceKm, entry.seconds)
                } else RoutineTarget()
                plannedSets += SetEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    exerciseId = entry.exerciseId,
                    date = date,
                    weightKg = if (LogField.WEIGHT in fields) target.weightKg ?: prior?.weightKg else null,
                    reps = if (LogField.REPS in fields) target.reps ?: prior?.reps else null,
                    distanceKm = if (LogField.DISTANCE in fields) target.distanceKm ?: prior?.distanceKm else null,
                    durationSeconds = if (LogField.TIME in fields) target.seconds ?: prior?.durationSeconds else null,
                    note = "",
                    completed = false,
                    createdAt = now + plannedSets.size,
                    routinePlanned = true
                )
            }
        }
        if (plannedSets.isNotEmpty()) insertSets(plannedSets)
        return entries.first().exerciseId
    }

    @Query("SELECT comment FROM workout_comments WHERE date = :date")
    fun workoutComment(date: String): Flow<String?>

    @Upsert
    suspend fun saveWorkoutComment(comment: WorkoutCommentEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWorkoutComments(comments: List<WorkoutCommentEntity>): List<Long>

    @Query("DELETE FROM workout_comments WHERE date = :date")
    suspend fun deleteWorkoutComment(date: String)

    @Query("SELECT * FROM exercises ORDER BY category COLLATE NOCASE, name COLLATE NOCASE")
    fun exercises(): Flow<List<ExerciseEntity>>

    @Query("""
        SELECT DISTINCT sets.date FROM workout_sets AS sets
        JOIN exercises ON exercises.id = sets.exerciseId
        WHERE sets.deleted = 0
          AND (:category IS NULL OR exercises.category = :category)
          AND (:exerciseId IS NULL OR sets.exerciseId = :exerciseId)
        ORDER BY sets.date
    """)
    fun workoutDates(category: String?, exerciseId: String?): Flow<List<String>>

    @Query("SELECT * FROM workout_sets WHERE date = :date AND deleted = 0 ORDER BY createdAt, id")
    fun sets(date: String): Flow<List<SetEntity>>

    @Query("SELECT * FROM workout_sets WHERE exerciseId = :id AND deleted = 0 ORDER BY date, createdAt, id")
    fun history(id: String): Flow<List<SetEntity>>

    @Query("SELECT * FROM workout_sets WHERE date = :date AND deleted = 0 ORDER BY createdAt, id")
    suspend fun setsForCopy(date: String): List<SetEntity>

    @Insert
    suspend fun insertSets(sets: List<SetEntity>)

    @Transaction
    suspend fun copyWorkout(source: String, destination: String, selectedIds: Set<String>?): Int {
        require(source != destination)
        val now = System.currentTimeMillis()
        val sourceSets = setsForCopy(source).filter { selectedIds == null || it.id in selectedIds }
        val copies = sourceSets.mapIndexed { index, set ->
            set.copy(
                id = java.util.UUID.randomUUID().toString(),
                date = destination,
                completed = false,
                createdAt = now + index,
                routinePlanned = false,
                updatedAt = now
            )
        }
        if (copies.isNotEmpty()) insertSets(copies)
        return copies.size
    }

    @Query("""
        UPDATE workout_sets SET date = :destination, updatedAt = :now
        WHERE date = :source AND id IN (:ids) AND deleted = 0
    """)
    suspend fun moveSets(source: String, destination: String, ids: List<String>, now: Long): Int

    @Transaction
    suspend fun moveWorkout(source: String, destination: String, selectedIds: Set<String>): Int {
        require(source != destination)
        val now = System.currentTimeMillis()
        return selectedIds.toList().chunked(500).sumOf { moveSets(source, destination, it, now) }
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

    @Query("UPDATE workout_sets SET deleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun deleteSet(id: String, now: Long)
}

@Database(entities = [ExerciseEntity::class, SetEntity::class, WorkoutCommentEntity::class,
        RoutineEntity::class, RoutineDayEntity::class, RoutineExerciseEntity::class, RoutineTargetEntity::class,
        MeasurementTypeEntity::class, MeasurementEntryEntity::class, MeasurementGoalEntity::class],
    version = 9, exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 8, to = 9)])
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
}
