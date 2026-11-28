package dev.cellularmonitor.ui.screen

import android.os.SystemClock
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import dev.cellularmonitor.R
import dev.cellularmonitor.data.model.lteDownlink
import dev.cellularmonitor.data.repository.MeasurementRepository
import dev.cellularmonitor.data.repository.MonitorState
import dev.cellularmonitor.data.repository.serving
import dev.cellularmonitor.data.source.ReportedCell
import dev.cellularmonitor.ui.component.EmptyState
import dev.cellularmonitor.ui.component.HomeTabs
import dev.cellularmonitor.ui.component.MonitorTopBar
import dev.cellularmonitor.ui.component.SectionHeader
import dev.cellularmonitor.ui.component.SignalPanel
import dev.cellularmonitor.ui.component.SpecGrid
import dev.cellularmonitor.ui.component.StatusBanner
import dev.cellularmonitor.ui.theme.AppTheme
import dev.cellularmonitor.ui.theme.radioTitle
import kotlinx.coroutines.delay
import java.util.Locale

private const val lightBarFlags =
    android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS

@Composable
fun MonitorScreen(repository: MeasurementRepository) {
    var showCells by rememberSaveable { mutableStateOf(false) }
    val cellListSession = rememberCellListSession(repository)
    val state by repository.state.collectAsState()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("display", 0) }
    var theme by remember { mutableStateOf(prefs.getString("theme", "auto") ?: "auto") }
    var settings by rememberSaveable { mutableStateOf(false) }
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
    AppTheme(dark) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = { if (!settings) HomeTabs(showCells) { showCells = it } }
        ) { padding ->
            val screen = when {
                settings -> Screen.SETTINGS
                showCells -> Screen.CELLS
                else -> Screen.OVERVIEW
            }
            Crossfade(
                screen,
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .wrapContentWidth()
                    .widthIn(max = 640.dp),
                animationSpec = tween(180), label = "screen"
            ) { target ->
                Column(Modifier.fillMaxSize()) {
                    val openSettings = { settings = true }
                    when (target) {
                        Screen.SETTINGS -> SettingsScreen(
                            theme,
                            { theme = it; prefs.edit().putString("theme", it).apply() }) {
                            settings = false
                        }

                        Screen.CELLS -> CellListScreen(cellListSession, openSettings)
                        Screen.OVERVIEW -> Overview(state, now, openSettings)
                    }
                }
            }
        }
    }
}

private enum class Screen { OVERVIEW, CELLS, SETTINGS }

@Composable
private fun Overview(state: MonitorState, now: Long, openSettings: () -> Unit) {
    val cell = state.serving
    val scroll = rememberScrollState()
    if (cell != null) {
        MonitorTopBar(
            radioTitle(cell.radio), stringResource(R.string.source_qmi), cell.timestamp, now,
            openSettings, scrolled = scroll.canScrollBackward
        )
        ServingOverview(cell, state.history, now, scroll)
        return
    }
    // Without a modem reading, fall back to the serving LTE cell Android reports.
    LteOverview { history, locationAllowed, requestLocation ->
        val fallback = history.lastOrNull()
        val status = state.status.ifBlank { stringResource(R.string.wait_source) }
        if (fallback != null) {
            MonitorTopBar(
                radioTitle(fallback.radio), stringResource(R.string.source_android),
                fallback.timestamp, now, openSettings, scrolled = scroll.canScrollBackward
            )
            ServingOverview(fallback, history, now, scroll) {
                StatusBanner(status, state.errorDetail, R.drawable.ic_info)
            }
        } else {
            MonitorTopBar(stringResource(R.string.app_name), null, null, now, openSettings)
            EmptyState(
                R.drawable.ic_signal, status, state.errorDetail,
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                action = if (locationAllowed) null else {
                    { LocationButton(requestLocation) }
                }
            )
        }
    }
}

@Composable
internal fun LocationButton(onClick: () -> Unit) {
    FilledTonalButton(onClick, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(
            painterResource(R.drawable.ic_location), null,
            Modifier
                .padding(end = 8.dp)
                .size(ButtonDefaults.IconSize)
        )
        Text(stringResource(R.string.grant))
    }
}

@Composable
private fun ServingOverview(
    cell: ReportedCell, history: List<ReportedCell>, now: Long, scroll: ScrollState,
    header: @Composable ColumnScope.() -> Unit = {}
) {
    val lte = cell.radio == "LTE"
    val downlink = if (lte) lteDownlink(cell.channel) else null
    val band = cell.band ?: downlink?.band
    val frequency = cell.frequencyKhz ?: cell.channel?.let { downlink?.frequencyKhz(it) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        header()
        SignalPanel(cell, history, now)
        SectionHeader(stringResource(if (lte) R.string.lte_serving else R.string.nr_serving))
        SpecGrid(
            listOf(
                "PLMN" to cell.plmn,
                "PCI" to cell.pci?.toString(),
                (if (lte) "ECI" else "NCI") to cell.identity?.toString(),
                "TAC" to cell.tac?.toString(),
            )
        )
        SectionHeader(stringResource(R.string.radio))
        SpecGrid(
            listOf(
                stringResource(R.string.band) to band?.let { if (lte) "B$it" else "n$it" },
                (if (lte) "EARFCN" else "NR-ARFCN") to cell.channel?.toString(),
                stringResource(R.string.frequency) to
                        frequency?.let { String.format(Locale.ROOT, "%.3f MHz", it / 1000.0) },
                stringResource(R.string.bandwidth) to cell.bandwidthKhz?.let {
                    if (it % 1000 == 0) "${it / 1000} MHz"
                    else String.format(Locale.ROOT, "%.1f MHz", it / 1000.0)
                },
            )
        )
    }
}
