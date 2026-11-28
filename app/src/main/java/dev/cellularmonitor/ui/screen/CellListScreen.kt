package dev.cellularmonitor.ui.screen

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import dev.cellularmonitor.ui.component.gradeName
import androidx.compose.foundation.lazy.rememberLazyListState
import dev.cellularmonitor.R
import dev.cellularmonitor.data.source.NrBeam
import dev.cellularmonitor.data.source.ReportedCell
import dev.cellularmonitor.data.source.preferredCellReport
import dev.cellularmonitor.ui.component.EmptyState
import dev.cellularmonitor.ui.component.GradeBadge
import dev.cellularmonitor.ui.component.LevelBar
import dev.cellularmonitor.ui.component.MonitorTopBar
import dev.cellularmonitor.ui.component.Panel
import dev.cellularmonitor.ui.component.SectionHeader
import dev.cellularmonitor.ui.component.SignalScale
import dev.cellularmonitor.ui.component.StatusBanner
import dev.cellularmonitor.ui.component.gradeColor
import dev.cellularmonitor.ui.theme.AppTheme
import dev.cellularmonitor.ui.theme.formatSignal
import dev.cellularmonitor.ui.theme.radioTitle
import dev.cellularmonitor.ui.theme.tabular

@Composable
internal fun CellListScreen(session: CellListSession, openSettings: () -> Unit) {
    val context = LocalContext.current
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            session.locationAllowed = session.hasLocation()
        }
    val requestLocation = {
        permission.launch(
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        )
    }
    val eligible = session.eligible
    val reports = session.reports
    val now = session.now
    val preparing = session.preparing()
    val selected = if (preparing) null else preferredCellReport(eligible, reports, now)
    val radios =
        selected?.cells?.filter { it.role != R.string.neighbor }?.map { it.radio }?.distinct()
            .orEmpty()
    val list = rememberLazyListState()
    MonitorTopBar(
        when (radios.size) {
            0 -> stringResource(R.string.cells)
            1 -> radioTitle(radios.single())
            else -> radios.joinToString(" / ")
        },
        stringResource(selected?.source?.title ?: R.string.wait_source),
        selected?.cells?.maxOfOrNull { it.timestamp }, now, openSettings,
        scrolled = list.canScrollBackward
    )
    val secureFrames = eligible.maxOfOrNull { reports[it]?.secureNrFrames ?: 0 } ?: 0
    val secureStatus = context.getString(R.string.secure, secureFrames)
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!session.locationAllowed && selected != null) item(key = "location") {
            StatusBanner(
                stringResource(R.string.grant), stringResource(R.string.location_info),
                R.drawable.ic_location, Modifier.animateItem()
            ) {
                Box(Modifier.padding(top = 6.dp)) { LocationButton(requestLocation) }
            }
        }
        if (selected == null) {
            item(key = "status") {
                val status = when {
                    preparing -> context.getString(R.string.loading)
                    secureFrames > 0 -> secureStatus
                    eligible.any { it !in reports } -> context.getString(R.string.loading)
                    eligible.any { reports[it]?.cells?.isNotEmpty() == true } ->
                        context.getString(R.string.expired)

                    else -> eligible.firstNotNullOfOrNull { reports[it]?.message?.takeIf(String::isNotBlank) }
                        ?: context.getString(R.string.empty)
                }
                EmptyState(
                    R.drawable.nav_cells, status,
                    if (session.locationAllowed) null else stringResource(R.string.location_info),
                    Modifier
                        .fillParentMaxHeight(.85f)
                        .animateItem(),
                    action = if (session.locationAllowed) null else {
                        { LocationButton(requestLocation) }
                    }
                )
            }
            return@LazyColumn
        }
        val (neighbors, serving) = selected.cells.partition { it.role == R.string.neighbor }
        items(serving, key = { it.key }) { ServingCellCard(it, Modifier.animateItem()) }
        if (neighbors.isEmpty()) item(key = "no neighbors") {
            Text(
                if (secureFrames > 0) secureStatus else stringResource(R.string.no_neighbors),
                Modifier
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .animateItem(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            item(key = "neighbors") {
                SectionHeader(
                    stringResource(R.string.neighbors_header), Modifier.animateItem(),
                    trailing = neighbors.size.toString()
                )
            }
            // Intra-frequency neighbours share the serving channel, so only others show theirs.
            val servingChannels = serving.mapNotNull { it.channel }.toSet()
            items(neighbors, key = { it.key }) {
                NeighborCellCard(
                    it, it.channel?.takeIf { channel -> channel !in servingChannels },
                    Modifier.animateItem()
                )
            }
        }
    }
}

private val ReportedCell.key get() = "$radio $role $channel $pci $identity $plmn"

private fun withUnit(value: Double?, unit: String) =
    if (value == null) formatSignal(null) else "${formatSignal(value)} $unit"

private val ReportedCell.channelLabel
    get() = when (radio) {
        "NR" -> "NR-ARFCN"; "LTE" -> "EARFCN"; else -> "ARFCN"
    }

/** Serving cells get the full treatment: identity, grade, secondary metrics and beams. */
@Composable
private fun ServingCellCard(cell: ReportedCell, modifier: Modifier = Modifier) {
    val powerScale = SignalScale.power(cell.radio)
    val grade = powerScale.grade(cell.power)
    val accent by animateColorAsState(gradeColor(grade), label = "cell accent")
    Panel(
        modifier.semantics(mergeDescendants = true) {},
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = .45f))
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${cell.radio} · ${stringResource(cell.role)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    PciLabel(cell.pci, MaterialTheme.typography.headlineSmall)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PowerLabel(cell.power, MaterialTheme.typography.headlineSmall)
                    GradeBadge(grade)
                }
            }
            Text(
                listOfNotNull(
                    "${cell.channelLabel} ${cell.channel ?: "—"}",
                    cell.beams.singleOrNull()?.let { "SSB ${it.index}" },
                    cell.plmn?.let { "PLMN $it" },
                    cell.identity?.let { "${if (cell.radio == "NR") "NCI" else "ECI"} $it" },
                ).joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LevelBar(powerScale.position(cell.power), accent)
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                InlineMetric("RSRQ", cell.quality, "dB", SignalScale.quality(cell.radio))
                if (cell.signalType.isNotEmpty())
                    InlineMetric(cell.signalType, cell.ratio, "dB", SignalScale.ratio(cell.radio))
            }
            if (cell.beams.size > 1) {
                HorizontalDivider(color = AppTheme.palette.hairline)
                BeamTable(cell.beams)
            }
        }
    }
}

/** Neighbours sit under their own header, so they drop the role and keep to three lines. */
@Composable
private fun NeighborCellCard(cell: ReportedCell, channel: Int?, modifier: Modifier = Modifier) {
    val powerScale = SignalScale.power(cell.radio)
    val grade = powerScale.grade(cell.power)
    val accent by animateColorAsState(gradeColor(grade), label = "cell accent")
    Panel(modifier.semantics(mergeDescendants = true) {}, shape = RoundedCornerShape(20.dp)) {
        Column(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PciLabel(cell.pci, MaterialTheme.typography.titleLarge, Modifier.weight(1f))
                PowerLabel(cell.power, MaterialTheme.typography.titleLarge)
            }
            LevelBar(powerScale.position(cell.power), accent, height = 4.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(
                        "RSRQ ${withUnit(cell.quality, "dB")}",
                        cell.ratio?.let { "${cell.signalType.ifEmpty { "SNR" }} ${withUnit(it, "dB")}" },
                        cell.beams.singleOrNull()?.let { "SSB ${it.index}" },
                        channel?.let { "${cell.channelLabel} $it" },
                    ).joinToString("  ·  "),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    gradeName(grade), Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.labelMedium, color = accent
                )
            }
            if (cell.beams.size > 1) BeamTable(cell.beams)
        }
    }
}

@Composable
private fun PciLabel(pci: Int?, style: TextStyle, modifier: Modifier = Modifier) {
    Row(modifier) {
        Text(
            "PCI", Modifier.alignByBaseline(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            pci?.toString() ?: "—",
            Modifier
                .alignByBaseline()
                .padding(start = 6.dp),
            style = style.tabular()
        )
    }
}

@Composable
private fun PowerLabel(power: Double?, style: TextStyle) {
    Row {
        Text(formatSignal(power), Modifier.alignByBaseline(), style = style.tabular())
        Text(
            "dBm",
            Modifier
                .alignByBaseline()
                .padding(start = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InlineMetric(label: String, value: Double?, unit: String, scale: SignalScale) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(6.dp)
                .background(gradeColor(scale.grade(value)), CircleShape)
        )
        Text(
            label, Modifier.padding(start = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            withUnit(value, unit), Modifier.padding(start = 6.dp),
            style = MaterialTheme.typography.bodyMedium.tabular()
        )
    }
}

private val beamIndexWidth = 36.dp
private val beamPowerWidth = 56.dp
private val beamQualityWidth = 48.dp

@Composable
private fun BeamTable(beams: List<NrBeam>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val header = MaterialTheme.typography.labelMedium
            val ink = MaterialTheme.colorScheme.onSurfaceVariant
            Text(
                stringResource(R.string.beams), Modifier.weight(1f), style = header, color = ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("RSRP", Modifier.width(beamPowerWidth), style = header, color = ink, textAlign = TextAlign.End)
            Text("RSRQ", Modifier.width(beamQualityWidth), style = header, color = ink, textAlign = TextAlign.End)
        }
        for (beam in beams) {
            val grade = SignalScale.NR_POWER.grade(beam.power)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "#${beam.index}", Modifier.width(beamIndexWidth),
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LevelBar(
                    SignalScale.NR_POWER.position(beam.power), gradeColor(grade),
                    Modifier.weight(1f), height = 6.dp
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    formatSignal(beam.power), Modifier.width(beamPowerWidth),
                    style = MaterialTheme.typography.bodyMedium.tabular(), textAlign = TextAlign.End
                )
                Text(
                    formatSignal(beam.quality), Modifier.width(beamQualityWidth),
                    style = MaterialTheme.typography.bodyMedium.tabular(), textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
