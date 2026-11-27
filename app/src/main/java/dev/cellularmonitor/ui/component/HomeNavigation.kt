package dev.cellularmonitor.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.cellularmonitor.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadioHeader(
    radio: String?,
    source: Int?,
    openSettings: () -> Unit,
    status: String? = null
) {
    TopAppBar(windowInsets = androidx.compose.foundation.layout.WindowInsets(0), title = {
        Column {
            if (status.isNullOrBlank()) {
                Text(
                    radio ?: stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    stringResource(source ?: R.string.wait_source),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    status, style = MaterialTheme.typography.headlineSmall, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }, actions = {
        IconButton(onClick = openSettings) {
            Icon(painterResource(R.drawable.nav_settings), stringResource(R.string.settings))
        }
    })
}

@Composable
internal fun HomeTabs(cells: Boolean, onChange: (Boolean) -> Unit) {
    NavigationBar {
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

