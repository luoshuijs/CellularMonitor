package dev.cellularmonitor.ui.screen

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.cellularmonitor.R
import dev.cellularmonitor.data.repository.appendHistory
import dev.cellularmonitor.data.source.AndroidCellSource
import dev.cellularmonitor.data.source.ReportedCell

@Composable
internal fun LteOverview(content: @Composable (List<ReportedCell>) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    fun permitted() =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    var allowed by remember { mutableStateOf(permitted()) }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            allowed = permitted()
        }
    var history by remember { mutableStateOf(emptyList<ReportedCell>()) }
    LaunchedEffect(context, lifecycle, allowed) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            allowed = permitted()
            history = emptyList()
            if (allowed) AndroidCellSource(context).reports().collect { report ->
                val now = SystemClock.elapsedRealtime()
                val serving =
                    report.cells.filter { it.radio == "LTE" && it.role != R.string.neighbor && now - it.timestamp in 0..30000 }
                        .minByOrNull { if (it.role == R.string.primary) 0 else 1 }
                history = appendHistory(history, serving, 25000)
            }
        }
    }
    content(history)
    if (!allowed) TextButton(onClick = {
        request.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }) { Text(stringResource(R.string.grant)) }
}
