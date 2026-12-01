package com.setly.fitness.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.setly.fitness.domain.WorkoutGroup
import java.time.LocalDate

@Entity(tableName = "workout_groups")
data class WorkoutGroupEntity(
    @PrimaryKey val id: String,
    val date: String,
    val name: String,
    @ColumnInfo(defaultValue = "0") val autoAdvance: Boolean,
    @ColumnInfo(defaultValue = "1") val startRestTimer: Boolean,
    val colourArgb: Int? = null
)

@Entity(
    tableName = "workout_group_members",
    primaryKeys = ["date", "exerciseId"],
    foreignKeys = [
        ForeignKey(entity = WorkoutGroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("groupId"), Index("exerciseId")]
)
data class WorkoutGroupMemberEntity(val date: String, val exerciseId: String, val groupId: String, val position: Int)

data class WorkoutGroupWithMembers(
    @Embedded val group: WorkoutGroupEntity,
    @Relation(parentColumn = "id", entityColumn = "groupId") val members: List<WorkoutGroupMemberEntity>
) {
    fun toDomain() = WorkoutGroup(group.id, LocalDate.parse(group.date), group.name,
        members.sortedBy { it.position }.map { it.exerciseId }, group.autoAdvance, group.startRestTimer, group.colourArgb)
}
