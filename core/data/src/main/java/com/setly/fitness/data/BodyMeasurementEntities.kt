package com.setly.fitness.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "measurement_types")
data class MeasurementTypeEntity(@PrimaryKey val id: String, val name: String, val unit: String)

@Entity(
    tableName = "measurement_entries",
    indices = [Index("typeId", "date")],
    foreignKeys = [ForeignKey(
        entity = MeasurementTypeEntity::class,
        parentColumns = ["id"], childColumns = ["typeId"], onDelete = ForeignKey.RESTRICT
    )]
)
data class MeasurementEntryEntity(
    @PrimaryKey val id: String,
    val typeId: String,
    val date: String,
    val value: Double,
    val time: String,
    val comment: String
)

@Entity(
    tableName = "measurement_goals",
    foreignKeys = [ForeignKey(
        entity = MeasurementTypeEntity::class,
        parentColumns = ["id"], childColumns = ["typeId"], onDelete = ForeignKey.CASCADE
    )]
)
data class MeasurementGoalEntity(@PrimaryKey val typeId: String, val target: Double, val direction: String)
