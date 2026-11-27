package dev.cellularmonitor.data.source

internal data class CellSelection(val source: CellSource, val cells: List<ReportedCell>)

private data class RadioIdentity(
    val radio: String, val plmn: String?, val channel: Int?, val pci: Int?,
    val globalId: Long?
)

private fun ReportedCell.availableFields() =
    listOf(pci, channel, identity, plmn, power, quality, ratio).count { it != null }

internal fun preferredCellReport(
    sources: List<CellSource>, reports: Map<CellSource, CellReport>, now: Long,
): CellSelection? {
    // Input order breaks ties for equally complete, fresh reports.
    val candidates = sources.mapNotNull { source ->
        val fresh = reports[source]?.cells.orEmpty().filter {
            now - it.timestamp in 0L..30_000L &&
                    (it.identity != null || (it.pci != null && it.channel != null))
        }
        val cells = fresh.groupBy {
            RadioIdentity(it.radio, it.plmn, it.channel, it.pci, it.identity)
        }.values.map { entries ->
            entries.maxWith(compareBy<ReportedCell> { it.availableFields() }.thenBy { it.timestamp })
        }
        if (cells.isEmpty()) null else CellSelection(source, cells)
    }
    return candidates.maxWithOrNull(compareBy<CellSelection> { it.cells.size }
        .thenBy { it.cells.sumOf { cell -> cell.beams.size } }
        .thenBy { it.cells.sumOf { cell -> cell.availableFields() } })
}

