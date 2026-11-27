package dev.cellularmonitor.data.repository

import dev.cellularmonitor.R
import dev.cellularmonitor.data.model.lteDownlink
import dev.cellularmonitor.data.source.ReportedCell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServingHistoryTest {
    private val lte = ReportedCell("LTE", R.string.serving, 400, 1750, -75.3, -3.9,
        14.0, 12000, "SNR", 220139569, "460-11")

    @Test fun keepsOnlyContinuousSamplesFromOneServingCell() {
        val current = lte.copy(timestamp = 13000)
        assertEquals(listOf(lte, current), appendHistory(listOf(lte), current, 5000))
        for (other in listOf(current.copy(radio = "NR"), current.copy(pci = 3),
            current.copy(identity = 42), current.copy(timestamp = 19000))) {
            assertEquals(listOf(other), appendHistory(listOf(lte), other, 5000))
        }
        assertEquals(listOf(lte), appendHistory(listOf(lte), lte, 5000))
        assertTrue(appendHistory(listOf(lte), null, 5000).isEmpty())
    }

    @Test fun resolvesDownlinkFrequencyOnlyForKnownChannels() {
        val band = requireNotNull(lteDownlink(1750))
        assertEquals(3, band.band)
        assertEquals(1860000L, band.frequencyKhz(1750))
        assertNull(lteDownlink(null))
        assertNull(lteDownlink(65535))
    }
}
