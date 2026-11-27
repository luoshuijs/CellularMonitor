package dev.cellularmonitor.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cellularmonitor.R
import dev.cellularmonitor.data.source.ReportedCell
import kotlin.math.ceil
import kotlin.math.floor

private enum class Metric(val unit: String, val step: Int, val read: (ReportedCell) -> Double?) {
    RSRP("dBm", 5, ReportedCell::power),
    RSRQ("dB", 2, ReportedCell::quality),
    SNR("dB", 5, ReportedCell::ratio),
}

private val mint = Color(0xff9aefca)
private val muted = Color(0xffb1c6bf)
private fun formatSignal(value: Double?) =
    value?.let { "%.1f".format(it) } ?: "—"

@Composable
fun SignalHistory(cell: ReportedCell, history: List<ReportedCell>, now: Long) {
    var selected by rememberSaveable { mutableStateOf(Metric.RSRP) }
    fun label(metric: Metric) =
        if (metric == Metric.SNR) cell.signalType.ifEmpty { "SNR" } else metric.name

    val value = cell.let(selected.read)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xff102d29))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {

            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.history),
                color = muted,
                style = MaterialTheme.typography.labelMedium
            )
        }
        val scale = when (selected) {
            Metric.RSRP -> if (cell.radio == "LTE") SignalScale.LTE_POWER else SignalScale.NR_POWER
            Metric.RSRQ -> if (cell.radio == "LTE") SignalScale.LTE_QUALITY else SignalScale.NR_QUALITY
            Metric.SNR -> if (cell.radio == "LTE") SignalScale.LTE_RATIO else SignalScale.NR_RATIO
        }
        SignalMeter(label(selected), value, scale, selected.unit, dark = true, onDarkCard = true)
        val values = history.mapNotNull(selected.read)
        val step = selected.step
        val low = floor((values.minOrNull() ?: 0.0) / (step.toDouble())).toInt() * step
        val high =
            maxOf(low + step, ceil((values.maxOrNull() ?: 0.0) / (step.toDouble())).toInt() * step)
        val end = maxOf(now, cell.timestamp)
        val trend =
            stringResource(R.string.trend, label(selected), formatSignal(value), selected.unit)
        Row {
            Column(
                Modifier
                    .height(92.dp)
                    .width(36.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                for (tick in listOf(high, low)) Text(
                    if (values.isEmpty()) "—" else tick.toString(),
                    color = muted, style = MaterialTheme.typography.labelSmall
                )
            }
            Canvas(Modifier
                .weight(1f)
                .height(92.dp)
                .semantics {
                    contentDescription = trend
                }) {
                val inset = 4.dp.toPx()
                val height = size.height - 2 * inset
                for (level in 0..2) {
                    val y = inset + level * height / 2f
                    drawLine(
                        muted.copy(alpha = .24f),
                        Offset(0f, y),
                        Offset(size.width, y),
                        1.dp.toPx()
                    )
                }
                var previous: Offset? = null
                var last: Offset? = null
                for (sample in history) {
                    val age = end - sample.timestamp
                    val reading = selected.read(sample)
                    if (reading == null || age !in 0L..60000L) {
                        previous = null
                        last = null
                        continue
                    }
                    val x = inset + (1f - age / 60000f) * (size.width - 2 * inset)
                    val y = inset + (high - reading.toFloat()) / (high - low) * height
                    val point = Offset(x, y)
                    previous?.let { drawLine(mint, it, point, 2.dp.toPx()) }
                    previous = point
                    last = point
                }
                last?.let { drawCircle(mint, 3.dp.toPx(), it) }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Metric.entries.forEach { metric ->
                val active = metric == selected
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) mint else Color(0xff21433d))
                        .selectable(active, role = Role.Tab) { selected = metric }
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                ) {
                    val ink = if (active) Color(0xff12332b) else Color.White
                    Text(label(metric), color = ink, style = MaterialTheme.typography.labelMedium)
                    Text(
                        formatSignal(cell.let(metric.read)), color = ink,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
