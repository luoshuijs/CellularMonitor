package dev.cellularmonitor.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cellularmonitor.R
import dev.cellularmonitor.data.source.ReportedCell
import dev.cellularmonitor.ui.theme.AppTheme
import dev.cellularmonitor.ui.theme.HeroNumber
import dev.cellularmonitor.ui.theme.formatSignal
import dev.cellularmonitor.ui.theme.tabular
import kotlin.math.ceil
import kotlin.math.floor

private const val WINDOW_MS = 60_000L

private enum class Metric(
    val unit: String, val step: Int, val title: Int, val read: (ReportedCell) -> Double?
) {
    RSRP("dBm", 5, R.string.metric_rsrp, ReportedCell::power),
    RSRQ("dB", 2, R.string.metric_rsrq, ReportedCell::quality),
    SNR("dB", 5, R.string.metric_snr, ReportedCell::ratio);

    fun scale(radio: String) = when (this) {
        RSRP -> SignalScale.power(radio)
        RSRQ -> SignalScale.quality(radio)
        SNR -> SignalScale.ratio(radio)
    }
}

/** The serving cell's selected metric: large reading, grade gauge and the last minute. */
@Composable
internal fun SignalPanel(
    cell: ReportedCell, history: List<ReportedCell>, now: Long, modifier: Modifier = Modifier
) {
    var selected by rememberSaveable { mutableStateOf(Metric.RSRP) }
    fun label(metric: Metric) =
        if (metric == Metric.SNR) cell.signalType.ifEmpty { "SNR" } else metric.name

    val scale = selected.scale(cell.radio)
    val value = selected.read(cell)
    val grade = scale.grade(value)
    val accent by animateColorAsState(gradeColor(grade), label = "accent")
    Panel(modifier) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label(selected), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(selected.title),
                    Modifier
                        .weight(1f)
                        .padding(start = 8.dp, end = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                GradeBadge(grade)
            }
            Row(Modifier.padding(top = 6.dp)) {
                Text(formatSignal(value), Modifier.alignByBaseline(), style = HeroNumber)
                Text(
                    selected.unit,
                    Modifier
                        .alignByBaseline()
                        .padding(start = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SignalGauge(scale, value, Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 18.dp, bottom = 6.dp)) {
                Text(
                    stringResource(R.string.history), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SignalChart(
                history, selected.read, selected.step, now, accent,
                stringResource(R.string.trend, label(selected), formatSignal(value), selected.unit),
                Modifier
                    .fillMaxWidth()
                    .height(128.dp)
            )
            Row(
                Modifier
                    .padding(top = 18.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Metric.entries.forEach { metric ->
                    MetricTab(
                        label(metric), metric.read(cell), metric.scale(cell.radio),
                        metric == selected
                    ) { selected = metric }
                }
            }
        }
    }
}

@Composable
private fun RowScope.MetricTab(
    label: String, value: Double?, scale: SignalScale, selected: Boolean, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val container = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val ink = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .weight(1f)
            .clip(shape)
            .background(container)
            .border(1.dp, if (selected) Color.Transparent else AppTheme.palette.hairline, shape)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            label, style = MaterialTheme.typography.labelMedium,
            color = ink.copy(alpha = .72f), maxLines = 1
        )
        Text(
            formatSignal(value), style = MaterialTheme.typography.titleMedium.tabular(),
            color = ink, maxLines = 1
        )
        LevelBar(
            scale.position(value), gradeColor(scale.grade(value)),
            Modifier.padding(top = 4.dp), height = 4.dp
        )
    }
}

/** A line over the last minute with a fading fill; gaps in [history] break the line. */
@Composable
private fun SignalChart(
    history: List<ReportedCell>, read: (ReportedCell) -> Double?, step: Int, now: Long,
    color: Color, description: String, modifier: Modifier = Modifier
) {
    val end = maxOf(now, history.lastOrNull()?.timestamp ?: now)
    val runs = buildList<MutableList<Pair<Long, Double>>> {
        var segment: MutableList<Pair<Long, Double>>? = null
        for (sample in history) {
            val age = end - sample.timestamp
            val reading = read(sample)
            if (reading == null || age !in 0L..WINDOW_MS) {
                segment = null
                continue
            }
            if (segment == null) segment = mutableListOf<Pair<Long, Double>>().also { add(it) }
            segment.add(age to reading)
        }
    }
    val values = runs.flatten().map { it.second }
    val ticks = chartTicks(values, step)
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.tabular()
        .copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = AppTheme.palette.hairline
    val panel = AppTheme.palette.panel
    Canvas(modifier.semantics { contentDescription = description }) {
        val gutter = 40.dp.toPx()
        val top = 6.dp.toPx()
        val bottom = size.height - 6.dp.toPx()
        val right = size.width - 6.dp.toPx()
        val low = ticks.first()
        val high = ticks.last()
        fun x(age: Long) = gutter + (1f - age.toFloat() / WINDOW_MS) * (right - gutter)
        fun y(value: Double) = top + ((high - value) / (high - low)).toFloat() * (bottom - top)
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        for (tick in ticks) {
            val ty = y(tick)
            drawLine(grid, Offset(gutter, ty), Offset(size.width, ty), 1.dp.toPx(), pathEffect = dash)
            val layout = measurer.measure(formatSignal(tick, 0), labelStyle)
            drawText(
                layout,
                topLeft = Offset(gutter - 10.dp.toPx() - layout.size.width, ty - layout.size.height / 2f)
            )
        }
        val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val fill = Brush.verticalGradient(
            listOf(color.copy(alpha = .26f), color.copy(alpha = 0f)), startY = top, endY = bottom
        )
        for (run in runs) {
            if (run.size < 2) continue
            val line = Path()
            run.forEachIndexed { index, (age, value) ->
                if (index == 0) line.moveTo(x(age), y(value)) else line.lineTo(x(age), y(value))
            }
            val area = Path().apply {
                addPath(line)
                lineTo(x(run.last().first), bottom)
                lineTo(x(run.first().first), bottom)
                close()
            }
            drawPath(area, fill)
            drawPath(line, color, style = stroke)
        }
        runs.lastOrNull()?.lastOrNull()?.let { (age, value) ->
            val point = Offset(x(age), y(value))
            drawCircle(color.copy(alpha = .22f), 9.dp.toPx(), point)
            drawCircle(panel, 5.dp.toPx(), point)
            drawCircle(color, 3.5.dp.toPx(), point)
        }
    }
}

/** Gridline values covering [values] in multiples of [step], at most five lines. */
private fun chartTicks(values: List<Double>, step: Int): List<Double> {
    if (values.isEmpty()) return listOf(0.0, step.toDouble(), 2.0 * step)
    val min = values.min()
    val max = values.max()
    var size = step.toDouble()
    while (true) {
        var low = floor(min / size) * size
        var high = ceil(max / size) * size
        if (high - low < 2 * size) {
            low = floor((min + max) / 2 / size) * size - size
            high = low + 2 * size
            if (high < max) high += size
        }
        if ((high - low) / size <= 4) return generateSequence(low) { it + size }
            .takeWhile { it <= high + size / 2 }.toList()
        size *= 2
    }
}
