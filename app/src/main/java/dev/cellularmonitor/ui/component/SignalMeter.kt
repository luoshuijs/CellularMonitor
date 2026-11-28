package dev.cellularmonitor.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cellularmonitor.R
import dev.cellularmonitor.ui.theme.AppTheme
import dev.cellularmonitor.ui.theme.formatSignal
import dev.cellularmonitor.ui.theme.tabular

// Thresholds are Android 16 CarrierConfigManager defaults; carriers may override system signal
// levels. Floor and ceiling bound the meters drawn for each scale.
internal enum class SignalScale(val floor: Int, val ceiling: Int, private vararg val thresholds: Int) {
    NR_POWER(-140, -44, -110, -90, -80, -65),
    NR_QUALITY(-43, 20, -31, -19, -7, 6),
    NR_RATIO(-23, 40, -5, 5, 15, 30),
    LTE_POWER(-140, -44, -128, -118, -108, -98),
    LTE_QUALITY(-34, -3, -20, -17, -14, -11),
    LTE_RATIO(-20, 30, -3, 1, 5, 13);

    val cuts: List<Int> get() = thresholds.asList()

    fun grade(value: Double?): Int? =
        value?.takeIf { it.isFinite() }?.let { v -> thresholds.count { v >= it } }

    /** Where [value] sits on a meter of five equally wide grade zones, from 0 to 1. */
    fun position(value: Double?): Float? {
        val v = value?.takeIf { it.isFinite() }?.coerceIn(floor.toDouble(), ceiling.toDouble())
            ?: return null
        val stops = listOf(floor) + thresholds.asList() + ceiling
        val zone = (0 until 5).last { v >= stops[it] }
        return ((zone + (v - stops[zone]) / (stops[zone + 1] - stops[zone])) / 5).toFloat()
    }

    companion object {
        fun power(radio: String) = if (radio == "LTE") LTE_POWER else NR_POWER
        fun quality(radio: String) = if (radio == "LTE") LTE_QUALITY else NR_QUALITY
        fun ratio(radio: String) = if (radio == "LTE") LTE_RATIO else NR_RATIO
    }
}

private val gradeNames =
    listOf(R.string.level0, R.string.level1, R.string.level2, R.string.level3, R.string.level4)

@Composable
@ReadOnlyComposable
internal fun gradeColor(grade: Int?): Color =
    grade?.let { AppTheme.palette.grades[it] } ?: MaterialTheme.colorScheme.outline

@Composable
internal fun gradeName(grade: Int?) = stringResource(grade?.let(gradeNames::get) ?: R.string.unavailable)

@Composable
internal fun GradeBadge(grade: Int?, modifier: Modifier = Modifier) {
    val color by animateColorAsState(gradeColor(grade), label = "grade")
    Row(
        modifier
            .clip(CircleShape)
            .background(color.copy(alpha = .14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(gradeName(grade), color = color, style = MaterialTheme.typography.labelMedium)
    }
}

/** A thin bar filled to [position], for compact rows. */
@Composable
internal fun LevelBar(position: Float?, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val fraction by animateFloatAsState(position ?: 0f, label = "level")
    val tint by animateColorAsState(color, label = "level color")
    val track = AppTheme.palette.track
    Canvas(modifier.fillMaxWidth().height(height)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        if (position != null) drawRoundRect(
            tint, size = Size(maxOf(size.height, size.width * fraction), size.height),
            cornerRadius = radius
        )
    }
}

/** Five grade zones, filled up to the reading, with a marker and the threshold values below. */
@Composable
internal fun SignalGauge(scale: SignalScale, value: Double?, modifier: Modifier = Modifier) {
    val palette = AppTheme.palette
    val target = scale.position(value)
    val position by animateFloatAsState(
        target ?: 0f, spring(stiffness = Spring.StiffnessLow), label = "gauge"
    )
    val fill by animateColorAsState(gradeColor(scale.grade(value)), label = "gauge color")
    val marker = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.tabular()
        .copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val labels = scale.cuts.map { formatSignal(it.toDouble(), 0) }
    Canvas(modifier.fillMaxWidth().height(34.dp)) {
        val bar = 8.dp.toPx()
        val top = 4.dp.toPx()
        val gap = 3.dp.toPx()
        val segment = (size.width - 4 * gap) / 5
        val radius = CornerRadius(bar / 2)
        for (zone in 0 until 5) {
            val left = zone * (segment + gap)
            drawRoundRect(palette.grades[zone].copy(alpha = .2f), Offset(left, top), Size(segment, bar), radius)
            val filled = (position * 5 - zone).coerceIn(0f, 1f) * segment
            if (target != null && filled > 0f)
                drawRoundRect(fill, Offset(left, top), Size(maxOf(filled, bar), bar), radius)
        }
        if (target != null) {
            val zone = minOf(4, (position * 5).toInt())
            val x = zone * (segment + gap) + (position * 5 - zone) * segment
            val width = 3.dp.toPx()
            drawRoundRect(
                palette.panel, Offset(x - width, 0f), Size(width * 2, bar + 2 * top),
                CornerRadius(width)
            )
            drawRoundRect(
                marker, Offset(x - width / 2, 0f), Size(width, bar + 2 * top),
                CornerRadius(width / 2)
            )
        }
        labels.forEachIndexed { index, label ->
            val layout = measurer.measure(label, labelStyle)
            val center = (index + 1) * (segment + gap) - gap / 2
            drawText(
                layout,
                topLeft = Offset(center - layout.size.width / 2f, bar + 2 * top + 3.dp.toPx())
            )
        }
    }
}
