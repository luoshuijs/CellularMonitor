package dev.cellularmonitor.data.source

import dev.cellularmonitor.R
import dev.cellularmonitor.ui.screen.awaitingInitialReports
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferredCellReportTest {
    private class Source(override val title: Int) : CellSource {
        override fun reports() = emptyFlow<CellReport>()
    }
    private val nas = Source(R.string.source_qmi)
    private val android = Source(R.string.source_android)
    private val serving = ReportedCell("NR", R.string.registered, 165, 627264, -100.0, -10.0, 15.0,
        50000, "SNR", 34794754137, "460-01")
    private val neighbor = serving.copy(role = R.string.neighbor, pci = 632, identity = null)
    private fun select(vararg other: ReportedCell) = preferredCellReport(listOf(nas, android),
        mapOf(nas to CellReport(listOf(serving)), android to CellReport(other.toList())), 50000)

    @Test fun waitsForFirstMeasurementsButFallsBackAtTheDeadline() {
        val dci = Source(R.string.source_dci)
        val sources = listOf(nas, dci)
        val reports = mutableMapOf<CellSource, CellReport>(nas to CellReport(listOf(serving)))
        assertTrue(awaitingInitialReports(sources, reports, 0, 2000))
        reports[dci] = CellReport(awaitingFirstFrame = true)
        assertTrue(awaitingInitialReports(sources, reports, 1999, 2000))
        assertFalse(awaitingInitialReports(sources, reports, 2000, 2000))
        assertSame(nas, preferredCellReport(sources, reports, 50000)!!.source)
        reports[dci] = CellReport(listOf(serving, neighbor))
        assertFalse(awaitingInitialReports(sources, reports, 1000, 2000))
        assertSame(dci, preferredCellReport(sources, reports, 50000)!!.source)
    }
    @Test fun selectsOneCompleteListWhenNeighborsAreAvailable() {
        val choice = select(serving, neighbor)!!
        assertSame(android, choice.source)
        assertEquals(listOf(serving, neighbor), choice.cells)
    }
    @Test fun staleOrUnidentifiedRowsDoNotDisplaceSingleFreshServingCell() {
        assertSame(nas, select(serving, neighbor.copy(timestamp = 1000),
            neighbor.copy(pci = null, channel = null))!!.source)
    }
    @Test fun repeatedRowsDoNotIncreaseCoverage() {
        assertSame(nas, select(serving, serving.copy(timestamp = 49900))!!.source)
    }
    @Test fun selectsTheOnlyUsableReportAndExposesNoExpiredReport() {
        val candidates = mapOf<CellSource, CellReport>(nas to CellReport(message = "unavailable"),
            android to CellReport(listOf(serving)))
        assertSame(android, preferredCellReport(listOf(nas, android), candidates, 50001)!!.source)
        assertNull(preferredCellReport(listOf(nas, android), candidates, 81000))
    }
}
