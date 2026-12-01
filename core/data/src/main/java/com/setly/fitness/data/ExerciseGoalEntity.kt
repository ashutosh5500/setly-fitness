package com.setly.fitness.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.setly.fitness.domain.ExerciseGoal
import com.setly.fitness.domain.ExerciseGoalMetric
import java.time.LocalDate

@Entity(
    tableName = "exercise_goals",
    foreignKeys = [ForeignKey(
        entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exerciseId"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [Index("exerciseId")]
)
data class ExerciseGoalEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val metric: String,
    val target: Double,
    val startDate: String?,
    val targetDate: String?,
    val minimumReps: Int?,
    val title: String,
    val position: Int
) {
    fun toDomain() = ExerciseGoal(
        exerciseId, ExerciseGoalMetric.valueOf(metric), target,
        startDate?.let(LocalDate::parse), targetDate?.let(LocalDate::parse), minimumReps, title, id
    )

    companion object {
        fun from(goal: ExerciseGoal, position: Int = 0) = ExerciseGoalEntity(
            goal.id, goal.exerciseId, goal.metric.name, goal.target,
            goal.startDate?.toString(), goal.targetDate?.toString(), goal.minimumReps, goal.title, position
        )
    }
}
