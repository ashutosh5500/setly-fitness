package com.setly.fitness.domain.settings

import com.setly.fitness.domain.GraphMetric
import com.setly.fitness.domain.LogField
import java.math.BigDecimal
import java.math.RoundingMode

private const val KILOGRAMS_PER_POUND = 0.45359237
private const val KILOMETRES_PER_MILE = 1.609344

fun UnitSystem.displayWeight(kilograms: Double): Double =
    if (this == UnitSystem.IMPERIAL) kilograms / KILOGRAMS_PER_POUND else kilograms

fun UnitSystem.storedWeight(displayValue: Double): Double =
    if (this == UnitSystem.IMPERIAL) displayValue * KILOGRAMS_PER_POUND else displayValue

fun UnitSystem.displayDistance(kilometres: Double): Double =
    if (this == UnitSystem.IMPERIAL) kilometres / KILOMETRES_PER_MILE else kilometres

fun UnitSystem.storedDistance(displayValue: Double): Double =
    if (this == UnitSystem.IMPERIAL) displayValue * KILOMETRES_PER_MILE else displayValue

val UnitSystem.weightUnit: String get() = if (this == UnitSystem.IMPERIAL) "lbs" else "kgs"
val UnitSystem.distanceUnit: String get() = if (this == UnitSystem.IMPERIAL) "mi" else "km"

fun UnitSystem.fieldLabel(field: LogField): String = when (field) {
    LogField.WEIGHT -> if (this == UnitSystem.IMPERIAL) "Weight (lbs)" else "Weight (kg)"
    LogField.DISTANCE -> "Distance ($distanceUnit)"
    else -> field.label
}

/** Stable editable text; conversion never changes persisted base-unit measurements. */
fun editableNumber(value: Double): String = if (value.isFinite()) {
    BigDecimal.valueOf(value).setScale(8, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
} else ""

fun UnitSystem.graphValue(metric: GraphMetric, value: Double): Double = when (metric) {
    GraphMetric.ESTIMATED_ONE_REP_MAX, GraphMetric.MAX_WEIGHT, GraphMetric.MAX_VOLUME, GraphMetric.WORKOUT_VOLUME,
    GraphMetric.WORKOUT_WEIGHT, GraphMetric.WEIGHT_FOR_REPS, GraphMetric.PERSONAL_RECORDS -> displayWeight(value)
    GraphMetric.MAX_DISTANCE, GraphMetric.WORKOUT_DISTANCE, GraphMetric.MAX_SPEED -> displayDistance(value)
    GraphMetric.MAX_PACE -> if (this == UnitSystem.IMPERIAL) value * KILOMETRES_PER_MILE else value
    else -> value
}

fun UnitSystem.graphUnit(metric: GraphMetric): String = when (metric) {
    GraphMetric.ESTIMATED_ONE_REP_MAX, GraphMetric.MAX_WEIGHT, GraphMetric.WORKOUT_WEIGHT, GraphMetric.WEIGHT_FOR_REPS,
    GraphMetric.PERSONAL_RECORDS -> weightUnit
    GraphMetric.MAX_VOLUME, GraphMetric.WORKOUT_VOLUME -> "$weightUnit × reps"
    GraphMetric.MAX_DISTANCE, GraphMetric.WORKOUT_DISTANCE -> distanceUnit
    GraphMetric.MAX_SPEED -> "$distanceUnit/h"
    GraphMetric.MAX_PACE -> "min/$distanceUnit"
    else -> metric.unit
}
