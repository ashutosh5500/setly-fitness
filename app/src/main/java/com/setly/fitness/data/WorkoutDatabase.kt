package com.setly.fitness.data

import androidx.room.*
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.RoutineExercise
import com.setly.fitness.domain.RoutineStartMode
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

@Dao
interface WorkoutDao {
    @Transaction
    @Query("SELECT * FROM routines ORDER BY name COLLATE NOCASE, id")
    fun routines(): Flow<List<RoutineWithDays>>

    @Upsert
    suspend fun saveRoutine(routine: RoutineEntity)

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

    @Transaction
    suspend fun saveRoutineExercise(dayId: String, entry: RoutineExercise) {
        val exercises = routineExercises(dayId)
        require(exercises.none { it.id != entry.id && it.exerciseId == entry.exerciseId }) {
            "This exercise is already on the routine day."
        }
        val position = exercises.find { it.id == entry.id }?.position ?: ((exercises.lastOrNull()?.position ?: -1) + 1)
        val target = entry.target
        upsertRoutineExercise(RoutineExerciseEntity(entry.id, dayId, entry.exerciseId, position, entry.setCount,
            target.weightKg, target.reps, target.distanceKm, target.seconds))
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
            if (mode == RoutineStartMode.MANUAL) continue
            val fields = ExerciseType.valueOf(exercise.type).fields
            val previous = previousCompletedSets(entry.exerciseId, date)
            val useTargets = mode == RoutineStartMode.TARGETS
            repeat(entry.setCount) { index ->
                val prior = previous.getOrNull(index) ?: previous.lastOrNull()
                plannedSets += SetEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    exerciseId = entry.exerciseId,
                    date = date,
                    weightKg = if (LogField.WEIGHT in fields) entry.weightKg.takeIf { useTargets } ?: prior?.weightKg else null,
                    reps = if (LogField.REPS in fields) entry.reps.takeIf { useTargets } ?: prior?.reps else null,
                    distanceKm = if (LogField.DISTANCE in fields) entry.distanceKm.takeIf { useTargets } ?: prior?.distanceKm else null,
                    durationSeconds = if (LogField.TIME in fields) entry.seconds.takeIf { useTargets } ?: prior?.durationSeconds else null,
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
        RoutineEntity::class, RoutineDayEntity::class, RoutineExerciseEntity::class],
    version = 5, exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5)])
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
}
