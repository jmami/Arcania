package org.sinfonier.ui.settings

import android.text.format.Formatter
import androidx.annotation.OptIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.sinfonier.BuildConfig
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.data.ThemeMode
import org.sinfonier.ui.common.LocalNavActions
import org.sinfonier.ui.library.LibraryChip

@OptIn(UnstableApi::class)
@Composable
fun SettingsScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val app = context.container
    val settings by app.settings.settings.collectAsState()
    val nav = LocalNavActions.current
    var cacheBytes by remember { mutableLongStateOf(-1L) }
    var confirmDelete by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(Unit) { cacheBytes = withContext(Dispatchers.IO) { app.mediaCache.cacheSpace } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
    ) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium)
        }

        Group {
            Item(Icons.Rounded.Dns, stringResource(R.string.settings_server), settings.credentials?.baseUrl.orEmpty())
            Item(Icons.Rounded.Person, stringResource(R.string.settings_account), settings.credentials?.username.orEmpty())
            Row(Modifier.padding(start = 56.dp, bottom = 12.dp)) { LibraryChip() }
        }

        Group {
            val sync by app.sync.state.collectAsState()
            val lastSync = settings.lastSync
            val subtitle = when {
                sync.running -> stringResource(R.string.sync_running)
                sync.error != null -> stringResource(R.string.sync_error, sync.error!!)
                lastSync > 0 -> stringResource(
                    R.string.sync_last,
                    android.text.format.DateUtils.getRelativeTimeSpanString(lastSync, System.currentTimeMillis(), 60_000L).toString(),
                )
                else -> stringResource(R.string.sync_never)
            }
            Item(Icons.Rounded.Sync, stringResource(R.string.sync_now), subtitle) {
                if (!sync.running) app.appScope.launch(Dispatchers.IO) { app.sync.sync() }
            }
            if (sync.running) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 12.dp))
        }

        Group {
            SwitchItem(
                Icons.Rounded.CloudOff, stringResource(R.string.offline_mode), stringResource(R.string.offline_mode_desc),
                settings.offlineMode,
            ) { v -> app.appScope.launch { app.settings.setOfflineMode(v) } }
            val downloadBytes by app.downloads.totalBytes.collectAsState(0L)
            Item(
                Icons.Rounded.DownloadDone,
                stringResource(R.string.downloads),
                stringResource(R.string.downloads_used, Formatter.formatShortFileSize(context, downloadBytes)),
            ) { if (downloadBytes > 0) confirmDelete = true }
            if (confirmDelete) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    text = { Text(stringResource(R.string.delete_downloads_confirm)) },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            confirmDelete = false
                            app.appScope.launch { app.downloads.removeAll() }
                        }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
                    },
                )
            }
            SwitchItem(
                Icons.Rounded.AllInclusive, stringResource(R.string.autoplay), stringResource(R.string.autoplay_desc),
                settings.autoplay,
            ) { v -> app.appScope.launch { app.settings.setAutoplay(v) } }
        }

        Group {
            Item(Icons.Rounded.GraphicEq, stringResource(R.string.settings_quality_wifi), null)
            Row(
                Modifier.padding(start = 56.dp, end = 16.dp, bottom = 12.dp).fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 320, 192, 128).forEach { br ->
                    FilterChip(
                        selected = settings.maxBitRate == br,
                        onClick = { app.appScope.launch { app.settings.setMaxBitRate(br) } },
                        label = { Text(if (br == 0) stringResource(R.string.quality_original) else "$br") },
                    )
                }
            }
        }

        Group {
            Item(Icons.Rounded.Palette, stringResource(R.string.settings_theme), null)
            val modes = listOf(ThemeMode.SYSTEM to R.string.theme_system, ThemeMode.DARK to R.string.theme_dark, ThemeMode.LIGHT to R.string.theme_light)
            SingleChoiceSegmentedButtonRow(Modifier.padding(start = 56.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth()) {
                modes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { app.appScope.launch { app.settings.setThemeMode(mode) } },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                    ) { Text(stringResource(label)) }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { app.appScope.launch { app.settings.setDynamicColor(!settings.dynamicColor) } }
                    .padding(start = 56.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_dynamic), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.settings_dynamic_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(settings.dynamicColor, { v -> app.appScope.launch { app.settings.setDynamicColor(v) } })
            }
        }

        Group {
            Item(
                Icons.Rounded.Storage,
                stringResource(R.string.settings_cache),
                if (cacheBytes >= 0) stringResource(R.string.settings_cache_desc, Formatter.formatShortFileSize(context, cacheBytes)) else "…",
            ) {
                app.appScope.launch {
                    withContext(Dispatchers.IO) {
                        val cache = app.mediaCache
                        cache.keys.toList().forEach { runCatching { cache.removeResource(it) } }
                    }
                    cacheBytes = withContext(Dispatchers.IO) { app.mediaCache.cacheSpace }
                }
            }
            Item(Icons.Rounded.Info, stringResource(R.string.about), stringResource(R.string.about_desc) + "\nv" + BuildConfig.VERSION_NAME)
        }

        Group {
            Item(Icons.AutoMirrored.Rounded.Logout, stringResource(R.string.logout), null, tint = MaterialTheme.colorScheme.error) {
                app.player.stopAndClear()
                app.appScope.launch { app.settings.logout() }
            }
        }
    }
}

@Composable
private fun SwitchItem(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onChange)
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
    ) { Column(Modifier.padding(vertical = 4.dp)) { content() } }
}

@Composable
private fun Item(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (onClick != null && tint != MaterialTheme.colorScheme.primary) tint else MaterialTheme.colorScheme.onSurface)
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
