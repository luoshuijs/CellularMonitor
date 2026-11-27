package dev.cellularmonitor.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SignalScaleTest {
    @Test fun appliesInclusiveThresholdsWithoutRoundingMeasurements() {
        val boundaries = mapOf(
            SignalScale.NR_POWER to listOf(-110, -90, -80, -65),
            SignalScale.NR_QUALITY to listOf(-31, -19, -7, 6),
            SignalScale.NR_RATIO to listOf(-5, 5, 15, 30),
            SignalScale.LTE_POWER to listOf(-128, -118, -108, -98),
            SignalScale.LTE_QUALITY to listOf(-20, -17, -14, -11),
            SignalScale.LTE_RATIO to listOf(-3, 1, 5, 13),
        )
        boundaries.forEach { (scale, cuts) ->
            cuts.forEachIndexed { index, cut ->
                assertEquals(index, scale.grade(cut - 0.1))
                assertEquals(index + 1, scale.grade(cut.toDouble()))
            }
            assertNull(scale.grade(null))
            assertNull(scale.grade(Double.NaN))
        }
    }
}
