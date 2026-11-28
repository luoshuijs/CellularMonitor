package dev.cellularmonitor.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import dev.cellularmonitor.R

/** Corners for row [index] of [count] rows drawn as one rounded group. */
internal fun groupShape(index: Int, count: Int): Shape {
    val outer = 24.dp
    val inner = 6.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PreferenceRow(
    title: String, value: String, options: List<String>, selected: Int,
    enabled: Boolean = true, optionEnabled: (Int) -> Boolean = { true },
    shape: Shape = groupShape(0, 1),
    onSelect: (Int) -> Unit
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var press by remember { mutableStateOf<IntOffset?>(null) }
    var anchor by remember { mutableStateOf<IntOffset?>(null) }
    Box {
        Panel(shape = shape) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            press = awaitFirstDown(requireUnconsumed = false).position.round()
                        }
                    }
                    .clickable(enabled = enabled, role = Role.Button) {
                        anchor = press ?: IntOffset(size.width / 2, size.height / 2)
                        press = null
                    }
                    .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val ink = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .5f)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, color = ink)
                    Text(
                        value, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    painterResource(R.drawable.nav_down), null, Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else .5f)
                )
            }
        }
        val point = anchor
        if (point != null && enabled) {
            Box(
                Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset { point }
                    .size(0.dp)) {
                DropdownMenuPopup(expanded = true, onDismissRequest = { anchor = null }) {
                    DropdownMenuGroup(
                        shapes = MenuDefaults.groupShape(0, 1),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        options.forEachIndexed { index, label ->
                            SelectableDropdownMenuItem(
                                text = { Text(label) },
                                selected = selected == index,
                                enabled = optionEnabled(index),
                                shapes = MenuDefaults.itemShape(index, options.size),
                                selectedLeadingIcon = {
                                    Icon(painterResource(R.drawable.menu_check), null)
                                },
                                onClick = { anchor = null; onSelect(index) })
                        }
                    }
                }
            }
        }
    }
}
