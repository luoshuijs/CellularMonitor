package dev.cellularmonitor.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cellularmonitor.R

// Android 16 CarrierConfigManager defaults; carriers may override system signal levels.
internal enum class SignalScale(private vararg val thresholds: Int) {
    NR_POWER(-110, -90, -80, -65),
    NR_QUALITY(-31, -19, -7, 6),
    NR_RATIO(-5, 5, 15, 30),
    LTE_POWER(-128, -118, -108, -98),
    LTE_QUALITY(-20, -17, -14, -11),
    LTE_RATIO(-3, 1, 5, 13);

    fun grade(value: Double?): Int? =
        value?.takeIf { it.isFinite() }?.let { v -> thresholds.count { v >= it } }
}

private val labels =
    listOf(R.string.level0, R.string.level1, R.string.level2, R.string.level3, R.string.level4)
private val lightColors =
    listOf(0xffa92d36, 0xffb45309, 0xff856500, 0xff217462, 0xff155a9d).map { Color(it) }
private val darkColors =
    listOf(0xffff9096, 0xffffb36c, 0xffead164, 0xff74d6b5, 0xff85bcff).map { Color(it) }

@Composable
internal fun SignalMeter(
    label: String,
    value: Double?,
    scale: SignalScale,
    unit: String,
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
    onDarkCard: Boolean = false
) {
    val grade = scale.grade(value)
    val level = stringResource(grade?.let(labels::get) ?: R.string.unavailable)
    val reading = if (grade == null) "—" else "%.1f %s".format(value, unit)
    val ink = if (onDarkCard) Color.White else MaterialTheme.colorScheme.onSurface
    val track =
        if (onDarkCard) Color(0xff38544e) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "$label  $reading",
                Modifier.weight(1f),
                color = ink,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(level, color = ink, style = MaterialTheme.typography.labelLarge)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(5) { index ->
                val color =
                    if (grade != null && index <= grade) (if (dark) darkColors else lightColors)[grade] else track
                Spacer(Modifier
                    .weight(1f)
                    .height(6.dp)
                    .background(color, RoundedCornerShape(3.dp)))
            }
        }
    }
}
