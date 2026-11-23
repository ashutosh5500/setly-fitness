package com.setly.fitness.domain

// All arithmetic uses hundredths of the selected unit to keep the two sides equal.
internal const val MAX_BAR_LOAD = 200_000
internal const val MAX_PLATE_PAIRS = 20

internal data class PlateStock(val weight: Int, val pairs: Int)

internal data class PlateLoad(val total: Int, val perSide: List<PlateStock>)

internal fun calculatePlateLoad(target: Int, bar: Int, inventory: List<PlateStock>): PlateLoad {
    require(bar in 0..target && target <= MAX_BAR_LOAD)
    require(inventory.all { it.weight in 1..MAX_BAR_LOAD && it.pairs in 0..MAX_PLATE_PAIRS })

    val limit = (target - bar) / 2
    val plates = inventory.filter { it.pairs > 0 && it.weight <= limit }.sortedBy { it.weight }
    val reachable = Array(plates.size + 1) { BooleanArray(limit + 1) }
    reachable[0][0] = true
    plates.forEachIndexed { index, plate ->
        val previous = reachable[index]
        val current = reachable[index + 1]
        // For each remainder, values separated by one plate weight form a sequence.
        // Restart the allowance wherever an amount was already possible with lighter plates.
        for (remainder in 0 until plate.weight) {
            var allowance = -1
            for (amount in remainder..limit step plate.weight) {
                if (previous[amount]) allowance = plate.pairs else allowance--
                current[amount] = allowance >= 0
            }
        }
    }

    val best = (limit downTo 0).first { reachable.last()[it] }
    var outstanding = best
    val perSide = buildList {
        for (index in plates.indices.reversed()) {
            val plate = plates[index]
            val count = (minOf(plate.pairs, outstanding / plate.weight) downTo 0).first { quantity ->
                reachable[index][outstanding - quantity * plate.weight]
            }
            if (count > 0) {
                add(plate.copy(pairs = count))
                outstanding -= count * plate.weight
            }
        }
    }
    return PlateLoad(bar + 2 * best, perSide)
}
