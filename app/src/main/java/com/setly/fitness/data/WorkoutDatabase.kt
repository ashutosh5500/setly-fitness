package com.setly.fitness.data

import androidx.room.*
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
    val deleted: Boolean = false
)

@Entity(tableName = "workout_comments")
data class WorkoutCommentEntity(
    @PrimaryKey val date: String,
    val comment: String
)

@Dao
interface WorkoutDao {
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

@Database(entities = [ExerciseEntity::class, SetEntity::class, WorkoutCommentEntity::class],
    version = 3, exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)])
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
}
