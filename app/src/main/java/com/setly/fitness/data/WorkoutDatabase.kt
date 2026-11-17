package com.setly.fitness.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "exercises", indices = [Index(value = ["name"], unique = true)])
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val type: String,
    val updatedAt: Long = System.currentTimeMillis()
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

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM exercises ORDER BY category COLLATE NOCASE, name COLLATE NOCASE")
    fun exercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM workout_sets WHERE date = :date AND deleted = 0 ORDER BY createdAt, id")
    fun sets(date: String): Flow<List<SetEntity>>

    @Query("SELECT * FROM workout_sets WHERE exerciseId = :id AND deleted = 0 ORDER BY date, createdAt, id")
    fun history(id: String): Flow<List<SetEntity>>

    @Query("SELECT * FROM workout_sets WHERE deleted = 0 AND date = (SELECT MAX(date) FROM workout_sets WHERE date < :date AND deleted = 0) ORDER BY createdAt, id")
    suspend fun previousWorkout(date: String): List<SetEntity>

    @Insert
    suspend fun insertSets(sets: List<SetEntity>)

    @Transaction
    suspend fun copyPreviousWorkout(date: String): Int {
        val now = System.currentTimeMillis()
        val copies = previousWorkout(date).mapIndexed { index, set ->
            set.copy(id = java.util.UUID.randomUUID().toString(), date = date,
                completed = false, createdAt = now + index, updatedAt = now)
        }
        insertSets(copies)
        return copies.size
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seed(exercises: List<ExerciseEntity>)

    @Insert
    suspend fun insertExercise(exercise: ExerciseEntity)

    @Upsert
    suspend fun saveSet(set: SetEntity)

    @Query("UPDATE workout_sets SET deleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun deleteSet(id: String, now: Long)
}

@Database(entities = [ExerciseEntity::class, SetEntity::class], version = 1, exportSchema = true)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
}
