package com.setly.fitness.domain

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
    val workoutComment: String?
)
