package com.setly.fitness

import com.setly.fitness.domain.PlateLoad
import com.setly.fitness.domain.PlateStock
import com.setly.fitness.domain.calculatePlateLoad
import org.junit.Assert.assertEquals
import org.junit.Test

class PlateLoadingTest {
    @Test fun findsExactLoadWhenGreedyWouldFallShort() {
        val load = calculatePlateLoad(800, 0, listOf(PlateStock(300, 1), PlateStock(200, 2)))
        assertEquals(PlateLoad(800, listOf(PlateStock(200, 2))), load)
    }

    @Test fun respectsPairInventoryAndNeverExceedsTarget() {
        val load = calculatePlateLoad(6001, 2000, listOf(PlateStock(1500, 1), PlateStock(250, 1), PlateStock(2000, 0)))
        assertEquals(PlateLoad(5500, listOf(PlateStock(1500, 1), PlateStock(250, 1))), load)
    }

    @Test fun returnsBareBarWhenNoBalancedPairFits() {
        assertEquals(PlateLoad(2000, emptyList()), calculatePlateLoad(2249, 2000, listOf(PlateStock(125, 3))))
    }
}
