package com.setly.fitness.domain


data class MeasurementExportRow(
    val date: String, val time: String, val name: String, val value: Double, val unit: String, val comment: String
)

data class WorkoutExportRow(
    val date: String,
    val exercise: String,
    val category: String,
    val weightKg: Double?,
    val reps: Int?,
    val distanceKm: Double?,
    val seconds: Int?,
    val completed: Boolean,
    val setNote: String,
    val workoutComment: String?,
    val exerciseType: String? = null,
    val routinePlanned: Boolean = false,
    val setId: String? = null
)
