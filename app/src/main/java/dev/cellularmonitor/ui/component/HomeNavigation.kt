package dev.cellularmonitor.ui.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.HorizontalDivider
import dev.cellularmonitor.ui.theme.AppTheme
import dev.cellularmonitor.R
import dev.cellularmonitor.ui.theme.tabular

private const val LIVE_MS = 3_000L
private const val STALE_MS = 30_000L

/**
 * Screen title with the data source underneath. When [timestamp] is known, the source is
 * prefixed with how fresh the reading is: a pulsing dot while live, then its age.
 */
@Composable
internal fun MonitorTopBar(
    title: String, source: String?, timestamp: Long?, now: Long, openSettings: () -> Unit,
    scrolled: Boolean = false
) {
    val divider by animateFloatAsState(if (scrolled) 1f else 0f, label = "top bar divider")
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title, Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                val age = timestamp?.let { (now - it).coerceAtLeast(0) }
                val freshness = when {
                    age == null -> null
                    age < LIVE_MS -> stringResource(R.string.live)
                    age < STALE_MS -> stringResource(R.string.age, age / 1000)
                    else -> stringResource(R.string.stale)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (age != null) FreshnessDot(
                        when {
                            age < LIVE_MS -> MaterialTheme.colorScheme.primary
                            age < STALE_MS -> MaterialTheme.colorScheme.outline
                            else -> MaterialTheme.colorScheme.error
                        },
                        pulsing = age < LIVE_MS
                    )
                    Text(
                        listOfNotNull(freshness, source).joinToString("  ·  "),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = openSettings) {
                Icon(
                    painterResource(R.drawable.nav_settings), stringResource(R.string.settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(Modifier.graphicsLayer { alpha = divider }, color = AppTheme.palette.hairline)
    }
}

@Composable
private fun FreshnessDot(color: Color, pulsing: Boolean) {
    val pulse by rememberInfiniteTransition(label = "live").animateFloat(
        1f, .3f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "live alpha"
    )
    Box(
        Modifier
            .size(7.dp)
            .graphicsLayer { alpha = if (pulsing) pulse else 1f }
            .background(color, CircleShape)
    )
}

@Composable
internal fun HomeTabs(cells: Boolean, onChange: (Boolean) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        NavigationBarItem(
            selected = !cells, onClick = { onChange(false) },
            icon = { Icon(painterResource(R.drawable.nav_overview), null) },
            label = { Text(stringResource(R.string.overview)) })
        NavigationBarItem(
            selected = cells, onClick = { onChange(true) },
            icon = { Icon(painterResource(R.drawable.nav_cells), null) },
            label = { Text(stringResource(R.string.cells)) })
    }
}
