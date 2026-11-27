package dev.cellularmonitor.ui.screen

import android.os.SystemClock
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.cellularmonitor.R
import dev.cellularmonitor.data.model.lteDownlink
import dev.cellularmonitor.data.repository.MeasurementRepository
import dev.cellularmonitor.data.repository.serving
import dev.cellularmonitor.data.source.ReportedCell
import dev.cellularmonitor.ui.component.HomeTabs
import dev.cellularmonitor.ui.component.RadioHeader
import dev.cellularmonitor.ui.component.SignalHistory
import kotlinx.coroutines.delay

private const val lightBarFlags =
    android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS

@Composable
fun MonitorScreen(repository: MeasurementRepository) {
    var showCells by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val cellListSession = rememberCellListSession(repository)
    val state by repository.state.collectAsState()
    val cell = state.serving
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(cell != null) {
        while (cell != null) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("display", 0) }
    var theme by remember { mutableStateOf(prefs.getString("theme", "auto") ?: "auto") }
    var settings by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(settings) { settings = false }
    val dark = when (theme) {
        "dark" -> true; "light" -> false; else -> isSystemInDarkTheme()
    }
    val activity = androidx.activity.compose.LocalActivity.current
    SideEffect {
        activity?.window?.insetsController?.setSystemBarsAppearance(
            if (dark) 0 else lightBarFlags, lightBarFlags
        )
    }
    val scheme = if (dark) darkColorScheme(primary = Color(0xff89dcce))
    else lightColorScheme(primary = Color(0xff006b60))
    MaterialTheme(colorScheme = scheme) {
        var dialogMessage by androidx.compose.runtime.saveable.rememberSaveable {
            mutableStateOf<String?>(
                null
            )
        }
        LaunchedEffect(state.errorDetail) {
            state.errorDetail?.let { dialogMessage = it }
        }
        dialogMessage?.let { message ->
            AlertDialog(
                onDismissRequest = { dialogMessage = null },
                title = { Text(stringResource(R.string.collection_error)) },
                text = { Text(message) },
                confirmButton = {
                    TextButton(onClick = {
                        dialogMessage = null
                    }) { Text(stringResource(android.R.string.ok)) }
                },
            )
        }
        Scaffold(bottomBar = { if (!settings) HomeTabs(showCells) { showCells = it } }) { padding ->
            Column(Modifier
                .fillMaxSize()
                .padding(padding)) {
                val openSettings = { settings = true }
                if (settings) {
                    SettingsScreen(
                        theme,
                        { theme = it; prefs.edit().putString("theme", it).apply() }) {
                        settings = false
                    }
                } else if (showCells) {
                    CellListScreen(cellListSession, openSettings)
                } else {
                    if (cell == null) {
                        LteOverview { history ->
                            val fallback = history.lastOrNull()
                            RadioHeader(
                                fallback?.radio,
                                fallback?.let { R.string.source_android },
                                openSettings,
                                state.status
                            )
                            if (fallback != null) ServingOverview(
                                fallback,
                                history,
                                SystemClock.elapsedRealtime()
                            )

                        }
                    } else {
                        RadioHeader(cell.radio, R.string.source_qmi, openSettings)
                        ServingOverview(cell, state.history, now)
                    }
                }
            }
        }
    }
}

@Composable
private fun ServingOverview(cell: ReportedCell, history: List<ReportedCell>, now: Long) {
    val lte = cell.radio == "LTE"
    val downlink = if (lte) lteDownlink(cell.channel) else null
    val band = cell.band ?: downlink?.band
    val frequency = cell.frequencyKhz ?: cell.channel?.let { downlink?.frequencyKhz(it) }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SignalHistory(cell, history, now)
        Text(
            stringResource(if (lte) R.string.lte_serving else R.string.nr_serving),
            style = MaterialTheme.typography.titleLarge
        )
        Card {
            Column(Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)) {
                Field("PLMN", cell.plmn)
                Field("PCI", cell.pci)
                Field(if (lte) "ECI" else "NCI", cell.identity)
                Field("TAC", cell.tac)
            }
        }
        Text(stringResource(R.string.radio), style = MaterialTheme.typography.titleLarge)
        Card {
            Column(Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)) {
                Field(stringResource(R.string.band), band?.let { if (lte) "B$it" else "n$it" })
                Field(if (lte) "EARFCN" else "NR-ARFCN", cell.channel)
                Field(
                    stringResource(R.string.frequency),
                    frequency?.let { "%.3f MHz".format(it / 1000.0) })
                Field(stringResource(R.string.bandwidth), cell.bandwidthKhz?.let {
                    if (it % 1000 == 0) "${it / 1000} MHz" else "%.1f MHz".format(it / 1000.0)
                })
            }
        }
    }
}

@Composable
private fun Field(label: String, value: Any?) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value?.toString() ?: "—", fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun MonitorStatusCard(status: String, modifier: Modifier = Modifier) {
    if (status.isBlank()) return
    Card(modifier.fillMaxWidth()) {
        Text(
            status, Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

