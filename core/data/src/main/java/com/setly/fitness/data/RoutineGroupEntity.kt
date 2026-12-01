package com.setly.fitness.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.setly.fitness.domain.RoutineGroup

@Entity(
    tableName = "routine_groups",
    foreignKeys = [ForeignKey(
        entity = RoutineDayEntity::class, parentColumns = ["id"], childColumns = ["dayId"], onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("dayId")]
)
data class RoutineGroupEntity(
    @PrimaryKey val id: String,
    val dayId: String,
    val name: String,
    val autoAdvance: Boolean,
    val startRestTimer: Boolean,
    val colourArgb: Int?
)

@Entity(
    tableName = "routine_group_members",
    primaryKeys = ["dayId", "exerciseId"],
    foreignKeys = [
        ForeignKey(entity = RoutineGroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("groupId"), Index("exerciseId")]
)
data class RoutineGroupMemberEntity(val dayId: String, val exerciseId: String, val groupId: String, val position: Int)

data class RoutineGroupWithMembers(
    @Embedded val group: RoutineGroupEntity,
    @Relation(parentColumn = "id", entityColumn = "groupId") val members: List<RoutineGroupMemberEntity>
) {
    fun toDomain() = RoutineGroup(group.id, group.name, members.sortedBy { it.position }.map { it.exerciseId },
        group.autoAdvance, group.startRestTimer, group.colourArgb)
}
