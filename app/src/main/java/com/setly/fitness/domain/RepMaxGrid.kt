package com.setly.fitness.domain

import java.time.LocalDate

const val MAX_GRID_REPS = 1000

data class RepMaxRecord(val exerciseId: String, val reps: Int, val weightKg: Double, val date: LocalDate)

data class RepMaxFavourite(
    val id: String,
    val name: String,
    val exerciseIds: List<String>,
    val repCounts: List<Int>,
    val isDefault: Boolean = false
) {
    init {
        require(id.isNotBlank() && name.isNotBlank())
        require(exerciseIds.all(String::isNotBlank))
        require(repCounts.all { it in 1..MAX_GRID_REPS })
    }
}

internal fun repMaxCells(records: List<RepMaxRecord>, columns: List<Int>): List<RepMaxRecord?> {
    val byReps = records.sortedBy { it.reps }
    return columns.map { reps ->
        val index = byReps.binarySearchBy(reps) { it.reps }
        byReps.getOrNull(if (index >= 0) index else -index - 1)
    }
}
