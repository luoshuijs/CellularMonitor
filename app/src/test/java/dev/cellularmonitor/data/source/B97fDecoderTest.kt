package dev.cellularmonitor.data.source

import dev.cellularmonitor.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class B97fDecoderTest {
    private val sample = requireNotNull(javaClass.getResourceAsStream("/b97f-2.10.bin")).use { it.readBytes() }

    @Test fun decodesMeasuredCellsAndKeepsBeamsWithinTheirCell() {
        val cells = requireNotNull(B97fDecoder.decode(sample, 1000)).cells
        assertEquals(setOf(165, 631, 632, 377, 630), cells.map { it.pci }.toSet())
        assertEquals(8, cells.sumOf { it.beams.size })
        assertEquals(R.string.serving, cells.first().role)
        assertEquals(listOf(2,1,3,0), cells.first().beams.map { it.index })
        val neighbor = cells.single { it.pci == 631 }
        assertEquals(627264, neighbor.channel)
        assertEquals(-110.4375, neighbor.beams.single().power!!, 0.00001)
    }

    @Test fun rejectsUnsupportedVersionAndCorruptedCounts() {
        assertNull(B97fDecoder.decode(sample.copyOf().apply { this[12] = 11 }, 1000))
        assertNull(B97fDecoder.decode(sample.copyOf().apply { this[37] = 3 }, 1000))
        assertNull(B97fDecoder.decode(sample.copyOf().apply { this[68] = 65 }, 1000))
        assertNull(B97fDecoder.decode(sample.copyOf(79), 1000))
    }
}
