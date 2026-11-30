package dev.cellularmonitor.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cellularmonitor.ui.theme.AppTheme
import dev.cellularmonitor.ui.theme.tabular

internal val PanelShape = RoundedCornerShape(24.dp)

@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    shape: Shape = PanelShape,
    color: Color = AppTheme.palette.panel,
    border: BorderStroke? = null,
    content: @Composable () -> Unit
) = Surface(
    modifier.fillMaxWidth(), shape = shape, color = color,
    contentColor = MaterialTheme.colorScheme.onSurface, border = border, content = content
)

@Composable
internal fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 2.dp)
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text, style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (trailing != null) Text(
            trailing,
            Modifier
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                .padding(horizontal = 8.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

/** Label and value pairs laid out two per row, separated by hairlines. */
@Composable
internal fun SpecGrid(items: List<Pair<String, String?>>, modifier: Modifier = Modifier) {
    val hairline = AppTheme.palette.hairline
    Panel(modifier) {
        SelectionContainer {
            Column {
                items.chunked(2).forEachIndexed { row, pair ->
                    if (row > 0) HorizontalDivider(color = hairline)
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        pair.forEachIndexed { column, (label, value) ->
                            if (column > 0) VerticalDivider(color = hairline)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 18.dp, vertical = 14.dp)
                                    .semantics(mergeDescendants = true) {},
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    label, style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    value ?: "—", style = MaterialTheme.typography.titleMedium.tabular(),
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (pair.size == 1) {
                            VerticalDivider(color = hairline)
                            Box(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/** An inline notice for collection problems that leave other data on screen. */
@Composable
internal fun StatusBanner(
    title: String, detail: String?, @DrawableRes icon: Int, modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Panel(modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                painterResource(icon), null, Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title, style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                if (!detail.isNullOrBlank()) Text(
                    detail, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = .8f)
                )
                action?.invoke()
            }
        }
    }
}

/**
 * A centred message for screens with nothing to show yet. It fills and scrolls the space it is
 * given, so it belongs at page level, not inside another vertically scrolling container.
 */
@Composable
internal fun EmptyState(
    @DrawableRes icon: Int, title: String, detail: String?, modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        Box(
            Modifier
                .padding(bottom = 10.dp)
                .size(76.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(icon), null, Modifier.size(34.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (!detail.isNullOrBlank()) Text(
            detail, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (action != null) Box(Modifier.padding(top = 12.dp)) { action() }
    }
}
