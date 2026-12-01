package com.setly.fitness.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(defaultValue = "''") val notes: String = ""
)

@Entity(
    tableName = "routine_days",
    foreignKeys = [ForeignKey(
        entity = RoutineEntity::class, parentColumns = ["id"], childColumns = ["routineId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("routineId")]
)
data class RoutineDayEntity(
    @PrimaryKey val id: String,
    val routineId: String,
    val name: String,
    val position: Int
)

@Entity(
    tableName = "routine_exercises",
    foreignKeys = [
        ForeignKey(
            entity = RoutineDayEntity::class, parentColumns = ["id"], childColumns = ["dayId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("dayId", "exerciseId"), Index("exerciseId")]
)
data class RoutineExerciseEntity(
    @PrimaryKey val id: String,
    val dayId: String,
    val exerciseId: String,
    val position: Int,
    val setCount: Int,
    val weightKg: Double?,
    val reps: Int?,
    val distanceKm: Double?,
    val seconds: Int?,
    val startMode: String? = null
)

@Entity(
    tableName = "routine_targets",
    primaryKeys = ["routineExerciseId", "position"],
    foreignKeys = [ForeignKey(
        entity = RoutineExerciseEntity::class, parentColumns = ["id"], childColumns = ["routineExerciseId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class RoutineTargetEntity(
    val routineExerciseId: String,
    val position: Int,
    val weightKg: Double?,
    val reps: Int?,
    val distanceKm: Double?,
    val seconds: Int?
)

data class RoutineExerciseWithTargets(
    @Embedded val entry: RoutineExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "routineExerciseId")
    val targets: List<RoutineTargetEntity>
)

data class RoutineDayWithExercises(
    @Embedded val day: RoutineDayEntity,
    @Relation(parentColumn = "id", entityColumn = "dayId", entity = RoutineExerciseEntity::class)
    val exercises: List<RoutineExerciseWithTargets>,
    @Relation(parentColumn = "id", entityColumn = "dayId", entity = RoutineGroupEntity::class)
    val groups: List<RoutineGroupWithMembers>
)

data class RoutineWithDays(
    @Embedded val routine: RoutineEntity,
    @Relation(parentColumn = "id", entityColumn = "routineId", entity = RoutineDayEntity::class)
    val days: List<RoutineDayWithExercises>
)
