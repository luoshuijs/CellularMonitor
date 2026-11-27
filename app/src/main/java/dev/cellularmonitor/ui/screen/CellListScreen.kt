package dev.cellularmonitor.ui.screen

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cellularmonitor.R
import dev.cellularmonitor.data.source.ReportedCell
import dev.cellularmonitor.data.source.preferredCellReport
import dev.cellularmonitor.ui.component.RadioHeader
import dev.cellularmonitor.ui.component.SignalMeter
import dev.cellularmonitor.ui.component.SignalScale

@Composable
internal fun CellListScreen(session: CellListSession, openSettings: () -> Unit) {
    val context = LocalContext.current
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            session.locationAllowed = session.hasLocation()
        }
    val eligible = session.eligible
    val reports = session.reports
    val now = session.now
    val preparing = session.preparing()
    val selected = if (preparing) null else preferredCellReport(eligible, reports, now)
    val radios =
        selected?.cells?.filter { it.role != R.string.neighbor }?.map { it.radio }?.distinct()
    RadioHeader(
        radios?.takeIf { it.isNotEmpty() }?.joinToString(" / "),
        selected?.source?.title,
        openSettings
    )
    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!session.locationAllowed) item {
            Text(stringResource(R.string.location_info))
            TextButton(onClick = {
                permission.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    )
                )
            }) { Text(stringResource(R.string.grant)) }
        }
        val secureFrames = eligible.maxOfOrNull { reports[it]?.secureNrFrames ?: 0 } ?: 0
        val secureStatus = context.getString(R.string.secure, secureFrames)
        if (selected != null) {
            if (selected.cells.none { it.role == R.string.neighbor }) {
                item {
                    Text(
                        if (secureFrames > 0) secureStatus else stringResource(R.string.no_neighbors),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            items(selected.cells) { CellCard(it) }
        } else {
            val status = when {
                preparing -> context.getString(R.string.loading)
                secureFrames > 0 -> secureStatus
                eligible.any { it !in reports } -> context.getString(R.string.loading)
                eligible.any { reports[it]?.cells?.isNotEmpty() == true } -> context.getString(R.string.expired)
                else -> eligible.firstNotNullOfOrNull { reports[it]?.message?.takeIf(String::isNotBlank) }
                    ?: context.getString(R.string.empty)
            }
            item { MonitorStatusCard(status) }
        }
    }
}

@Composable
internal fun CellCard(cell: ReportedCell) {
    val lte = cell.radio == "LTE"
    val frequency = when (cell.radio) {
        "NR" -> "NR-ARFCN"; "LTE" -> "EARFCN"; else -> "ARFCN"
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "${cell.radio} · ${stringResource(cell.role)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text("PCI ${cell.pci ?: "—"}  ·  $frequency ${cell.channel ?: "—"}")
            SignalMeter(
                "RSRP",
                cell.power,
                if (lte) SignalScale.LTE_POWER else SignalScale.NR_POWER,
                "dBm"
            )
            SignalMeter(
                "RSRQ",
                cell.quality,
                if (lte) SignalScale.LTE_QUALITY else SignalScale.NR_QUALITY,
                "dB"
            )
            if (cell.signalType.isNotEmpty()) SignalMeter(
                cell.signalType, cell.ratio,
                if (lte) SignalScale.LTE_RATIO else SignalScale.NR_RATIO, "dB"
            )
            if (cell.plmn != null || cell.identity != null) Text(
                "PLMN ${cell.plmn ?: "—"}  ·  ${if (cell.radio == "NR") "NCI" else "ECI"} ${cell.identity ?: "—"}",
                style = MaterialTheme.typography.bodySmall
            )
            for (beam in cell.beams) {
                Text("SSB ${beam.index}", style = MaterialTheme.typography.labelLarge)
                SignalMeter("RSRP", beam.power, SignalScale.NR_POWER, "dBm")
                SignalMeter("RSRQ", beam.quality, SignalScale.NR_QUALITY, "dB")
            }

        }
    }
}

