package dev.cellularmonitor.ui.screen

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cellularmonitor.R
import dev.cellularmonitor.core.root.RootUnavailableException
import dev.cellularmonitor.data.repository.NetworkChoice
import dev.cellularmonitor.data.repository.NetworkPreference
import dev.cellularmonitor.data.repository.NetworkSnapshot
import dev.cellularmonitor.ui.component.PreferenceRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun localizedContext(base: Context): Context {
    if (Build.VERSION.SDK_INT >= 33) return base
    val tag = base.getSharedPreferences("display", 0).getString("language", "").orEmpty()
    if (tag.isEmpty()) return base
    val config = Configuration(base.resources.configuration)
    config.setLocales(LocaleList.forLanguageTags(tag))
    return base.createConfigurationContext(config)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(theme: String, setTheme: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    val prefs = remember { context.getSharedPreferences("display", 0) }
    val language = if (Build.VERSION.SDK_INT >= 33)
        context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
    else prefs.getString("language", "").orEmpty()
    val network = remember { NetworkPreference(context) }
    var state by remember { mutableStateOf<NetworkSnapshot?>(null) }
    var rootMissing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(network) {
        val result = withContext(Dispatchers.IO) { runCatching { network.read() } }
        state = result.getOrNull()
        rootMissing = result.exceptionOrNull() is RootUnavailableException
        busy = false
    }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier
        .fillMaxSize()
        .nestedScroll(scroll.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            windowInsets = WindowInsets(0), scrollBehavior = scroll, navigationIcon = {
                IconButton(onClick = back) {
                    Icon(
                        painterResource(R.drawable.nav_back),
                        stringResource(R.string.back)
                    )
                }
            })
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val themes = listOf("auto", "light", "dark")
            val names = listOf(
                stringResource(R.string.automatic),
                stringResource(R.string.light),
                stringResource(R.string.dark)
            )
            val themeIndex = themes.indexOf(theme).coerceAtLeast(0)
            PreferenceRow(
                stringResource(R.string.appearance),
                names[themeIndex],
                names,
                themeIndex
            ) { setTheme(themes[it]) }

            val languages = listOf("", "zh-Hans", "en")
            val labels = listOf(stringResource(R.string.automatic), "简体中文", "English")
            val langIndex = languages.indexOfFirst {
                it == language || (it.isNotEmpty() && language.startsWith(it.substringBefore('-')))
            }
            PreferenceRow(
                stringResource(R.string.language),
                labels.getOrNull(langIndex) ?: language,
                labels,
                langIndex
            ) { index ->
                val key = languages[index]
                if (Build.VERSION.SDK_INT >= 33)
                    context.getSystemService(LocaleManager::class.java).applicationLocales =
                        LocaleList.forLanguageTags(key)
                else {
                    prefs.edit().putString("language", key).apply()
                    activity?.recreate()
                }
            }
            Spacer(Modifier.height(8.dp))
            val choices = listOf(NetworkChoice.NR_LTE, NetworkChoice.LTE, NetworkChoice.RESTORE)
            val modes = listOf(
                stringResource(R.string.nr_lte),
                stringResource(R.string.lte_only),
                stringResource(R.string.restore_network)
            )
            val current = state
            val index = when (current?.mask?.and((1L shl 18).inv())) {
                528384L -> 0; 4096L -> 1; else -> -1
            }
            val mode = when {
                busy -> stringResource(R.string.loading)
                rootMissing -> stringResource(R.string.root_missing)
                current == null -> stringResource(R.string.unavailable)
                else -> modes.getOrNull(index) ?: stringResource(R.string.system_network)
            }
            PreferenceRow(
                stringResource(R.string.network),
                mode,
                modes,
                index,
                enabled = !busy && current != null,
                optionEnabled = { choices[it] != NetworkChoice.RESTORE || current?.saved != null }) { option ->
                if (current == null) return@PreferenceRow
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            network.apply(
                                current,
                                choices[option]
                            )
                        }
                    }
                    failed = result.isFailure
                    state = result.getOrNull() ?: withContext(Dispatchers.IO) {
                        runCatching { network.read() }.onFailure {
                            android.util.Log.w(
                                "NetworkPreference",
                                "Network read failed",
                                it
                            )
                        }.getOrNull()
                    }
                    busy = false
                }
            }
            if (failed) AlertDialog(
                onDismissRequest = { failed = false },
                title = { Text(stringResource(R.string.network)) },
                text = { Text(stringResource(R.string.network_failed)) },
                confirmButton = {
                    TextButton(onClick = { failed = false }) {
                        Text(
                            stringResource(
                                android.R.string.ok
                            )
                        )
                    }
                },
            )
        }
    }
}


