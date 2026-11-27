package com.setly.fitness.domain

import java.time.LocalDate

data class WorkoutGroup(
    val id: String,
    val date: LocalDate,
    val name: String,
    val exerciseIds: List<String>,
    val autoAdvance: Boolean = true,
    val startRestTimer: Boolean = false,
    val colourArgb: Int? = null
) {
    fun nextExerciseId(currentId: String, logged: Set<String>, available: Set<String>): String? {
        if (!autoAdvance) return null
        val index = exerciseIds.indexOf(currentId)
        if (index < 0) return null
        return exerciseIds.drop(index + 1).firstOrNull { it in logged && it in available }
            ?: exerciseIds.firstOrNull { it != currentId && it !in logged && it in available }
            ?: exerciseIds.firstOrNull { it != currentId && it in available }
    }
}
