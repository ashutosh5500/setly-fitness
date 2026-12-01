package com.setly.fitness.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "routine_set_logs",
    foreignKeys = [
        ForeignKey(entity = SetEntity::class, parentColumns = ["id"], childColumns = ["workoutSetId"],
            onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = RoutineExerciseEntity::class, parentColumns = ["id"], childColumns = ["routineExerciseId"],
            onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("routineExerciseId", "position")]
)
data class RoutineSetLogEntity(
    @PrimaryKey val workoutSetId: String,
    val routineExerciseId: String,
    val position: Int
)
