package dev.cellularmonitor.ui.screen

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.cellularmonitor.R
import dev.cellularmonitor.data.repository.MeasurementRepository
import dev.cellularmonitor.data.source.CellReport
import dev.cellularmonitor.data.source.CellSource
import dev.cellularmonitor.data.source.cellSources
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

internal class CellListSession(
    private val context: Context,
    private val sources: List<CellSource>
) {
    val reports = mutableStateMapOf<CellSource, CellReport>()
    var locationAllowed by mutableStateOf(hasLocation())
    var now by mutableLongStateOf(SystemClock.elapsedRealtime())
    private var deadline by mutableLongStateOf(Long.MAX_VALUE)
    val eligible get() = sources.filter { locationAllowed || !it.requiresLocation }

    fun hasLocation() = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun start() {
        reports.clear()
        now = SystemClock.elapsedRealtime()
        deadline = now + 2000
    }

    fun preparing() = awaitingInitialReports(eligible, reports, now, deadline)
}

internal fun awaitingInitialReports(
    sources: List<CellSource>, reports: Map<CellSource, CellReport>,
    now: Long, deadline: Long
): Boolean =
    now < deadline && sources.any { reports[it]?.awaitingFirstFrame != false }

@Composable
internal fun rememberCellListSession(repository: MeasurementRepository): CellListSession {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val session =
        remember(context, repository) { CellListSession(context, cellSources(context, repository)) }
    val allowed = session.locationAllowed
    LaunchedEffect(lifecycle, session, allowed) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            session.locationAllowed = session.hasLocation()
            if (allowed != session.locationAllowed) return@repeatOnLifecycle
            session.start()
            try {
                for (source in session.eligible) launch {
                    source.reports().catch { error ->
                        Log.w("CellSources", context.getString(source.title), error)
                        emit(CellReport(message = context.getString(R.string.failed)))
                    }.collect {
                        session.now = SystemClock.elapsedRealtime()
                        session.reports[source] = it
                    }
                }
                while (true) {
                    delay(1000)
                    session.now = SystemClock.elapsedRealtime()
                }
            } finally {
                session.reports.clear()
            }
        }
    }
    return session
}
