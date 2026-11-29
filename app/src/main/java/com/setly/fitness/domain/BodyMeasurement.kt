package com.setly.fitness.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class MeasurementType(val id: String, val name: String, val unit: String) {
    val isBodyWeight: Boolean get() = id == BODY_WEIGHT_ID

    companion object {
        const val BODY_WEIGHT_ID = "body-weight"
        val BodyWeight = MeasurementType(BODY_WEIGHT_ID, "Body weight", "kg")

        val CommonMeasurements = listOf(
            MeasurementType("catalogue-body-fat", "Body Fat", "%"),
            MeasurementType("catalogue-neck", "Neck", "cm"),
            MeasurementType("catalogue-shoulders", "Shoulders", "cm"),
            MeasurementType("catalogue-chest", "Chest", "cm"),
            MeasurementType("catalogue-waist", "Waist", "cm"),
            MeasurementType("catalogue-hips", "Hips", "cm"),
            MeasurementType("catalogue-upper-arm-right", "Upper Arm (Right)", "cm"),
            MeasurementType("catalogue-upper-arm-left", "Upper Arm (Left)", "cm"),
            MeasurementType("catalogue-forearm-right", "Forearm (Right)", "cm"),
            MeasurementType("catalogue-forearm-left", "Forearm (Left)", "cm"),
            MeasurementType("catalogue-thigh-right", "Thigh (Right)", "cm"),
            MeasurementType("catalogue-thigh-left", "Thigh (Left)", "cm"),
            MeasurementType("catalogue-calf-right", "Calf (Right)", "cm"),
            MeasurementType("catalogue-calf-left", "Calf (Left)", "cm")
        )
    }
}

data class MeasurementEntry(
    val typeId: String,
    val date: LocalDate,
    val value: Double,
    val id: String = "local:$typeId:$date",
    val time: String = "",
    val comment: String = ""
)

data class FitNotesMeasurement(
    val id: String,
    val name: String,
    val unit: String,
    val date: LocalDate,
    val time: String,
    val value: Double,
    val comment: String
)

enum class GoalDirection(val label: String) {
    AT_MOST("At or below"), AT_LEAST("At or above"), EXACT("Exactly")
}

data class MeasurementGoal(val typeId: String, val target: Double, val direction: GoalDirection) {
    fun remaining(value: Double): Double = when (direction) {
        GoalDirection.AT_MOST -> (value - target).coerceAtLeast(0.0)
        GoalDirection.AT_LEAST -> (target - value).coerceAtLeast(0.0)
        GoalDirection.EXACT -> kotlin.math.abs(target - value)
    }
}

interface BodyMeasurementRepository {
    fun measurementGoal(typeId: String): Flow<MeasurementGoal?>
    suspend fun saveMeasurementGoal(goal: MeasurementGoal)
    suspend fun deleteMeasurementGoal(typeId: String)
    suspend fun measurementExportRows(): List<MeasurementExportRow>
    fun measurementTypes(): Flow<List<MeasurementType>>
    fun measurements(typeId: String): Flow<List<MeasurementEntry>>
    suspend fun addMeasurementType(type: MeasurementType)
    suspend fun renameMeasurementType(id: String, name: String)
    suspend fun removeMeasurementType(id: String)
    suspend fun changeMeasurementUnit(id: String, previousUnit: String, unit: String, factor: Double?)
    suspend fun saveMeasurement(entry: MeasurementEntry, editing: Boolean)
    suspend fun deleteMeasurement(id: String)
    suspend fun importFitNotesMeasurements(rows: List<FitNotesMeasurement>): FitNotesImportResult
}
