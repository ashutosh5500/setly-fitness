package com.setly.fitness

import com.setly.fitness.domain.GraphMetric
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayDistance
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.graphUnit
import com.setly.fitness.domain.settings.graphValue
import com.setly.fitness.domain.settings.storedDistance
import com.setly.fitness.domain.settings.storedWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayUnitsTest {
    @Test fun imperialUsesExactPhysicalConversionAndRoundTrips() {
        val units = UnitSystem.IMPERIAL
        assertEquals(100.0, units.displayWeight(45.359237), 0.000000001)
        assertEquals(45.359237, units.storedWeight(100.0), 0.000000001)
        assertEquals(1.0, units.displayDistance(1.609344), 0.000000001)
        assertEquals(1.609344, units.storedDistance(1.0), 0.000000001)
        assertEquals(73.125, units.storedWeight(units.displayWeight(73.125)), 0.000000001)
    }

    @Test fun graphUnitsConvertSpeedPaceAndVolumeConsistently() {
        val units = UnitSystem.IMPERIAL
        assertEquals(1000.0, units.graphValue(GraphMetric.WORKOUT_VOLUME, 453.59237), 0.000001)
        assertEquals(10.0, units.graphValue(GraphMetric.MAX_SPEED, 16.09344), 0.000001)
        assertEquals(8.04672, units.graphValue(GraphMetric.MAX_PACE, 5.0), 0.000001)
        assertEquals("min/mi", units.graphUnit(GraphMetric.MAX_PACE))
        assertEquals(5.0, units.graphValue(GraphMetric.WORKOUTS, 5.0), 0.0)
    }

    @Test fun inputTextAvoidsFloatingPointStepArtifacts() {
        assertEquals("0.3", editableNumber(0.1 + 0.2))
        assertEquals("100", editableNumber(UnitSystem.IMPERIAL.displayWeight(45.359237)))
        assertEquals("", editableNumber(Double.NaN))
    }
}
