package org.arcania.ui.settings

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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.DeleteSweep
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
import org.arcania.BuildConfig
import org.arcania.R
import org.arcania.container
import org.arcania.data.AccentMode
import org.arcania.data.ThemeMode
import org.arcania.data.ThemePalette
import org.arcania.ui.theme.LocalIsDark
import org.arcania.ui.theme.palettePreview
import org.arcania.ui.theme.AccentPresets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Language
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.library.LibraryChip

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
    val imageCache = coil3.SingletonImageLoader.get(context).diskCache
    var imageBytes by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(Unit) { imageBytes = withContext(Dispatchers.IO) { imageCache?.size ?: 0L } }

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
                if (!sync.running) app.appScope.launch(Dispatchers.IO) { app.sync.sync(full = true) }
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
            SwitchItem(
                Icons.Rounded.Headphones, stringResource(R.string.play_on_bluetooth), stringResource(R.string.play_on_bluetooth_desc),
                settings.playOnBluetooth,
            ) { v -> app.appScope.launch { app.settings.setPlayOnBluetooth(v) } }
            // Instant mix ingredients: at least one must stay selected.
            Column(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 12.dp)) {
                Text(stringResource(R.string.instant_mix), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.instant_mix_desc),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                ) {
                    org.arcania.data.MixCriterion.entries.forEach { c ->
                        val on = c in settings.instantMix
                        FilterChip(
                            selected = on,
                            onClick = {
                                val next = if (on) settings.instantMix - c else settings.instantMix + c
                                if (next.isNotEmpty()) app.appScope.launch { app.settings.setInstantMix(next) }
                            },
                            label = {
                                Text(
                                    stringResource(
                                        when (c) {
                                            org.arcania.data.MixCriterion.ARTIST -> R.string.mix_by_artist
                                            org.arcania.data.MixCriterion.GENRE -> R.string.mix_by_genre
                                            org.arcania.data.MixCriterion.YEAR -> R.string.mix_by_year
                                            org.arcania.data.MixCriterion.SIMILAR -> R.string.mix_by_similar
                                        }
                                    ),
                                    maxLines = 1,
                                )
                            },
                        )
                    }
                }
            }
        }

        PodcastSettings()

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
            // Predefined palettes: background tones plus a signature accent.
            Text(
                stringResource(R.string.palette), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 56.dp, top = 8.dp, bottom = 6.dp),
            )
            PalettePicker(settings.palette, settings.pureBlack) { p ->
                app.appScope.launch { app.settings.setPalette(p) }
            }
            // Accent colour source
            Text(
                stringResource(R.string.accent), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 56.dp, top = 8.dp, bottom = 6.dp),
            )
            val accents = buildList {
                add(AccentMode.PALETTE to R.string.accent_palette)
                add(AccentMode.ARTWORK to R.string.accent_artwork)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) add(AccentMode.SYSTEM to R.string.accent_system)
                add(AccentMode.CUSTOM to R.string.accent_custom)
            }
            SingleChoiceSegmentedButtonRow(Modifier.padding(start = 56.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth()) {
                accents.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = settings.accentMode == mode,
                        onClick = { app.appScope.launch { app.settings.setAccentMode(mode) } },
                        shape = SegmentedButtonDefaults.itemShape(i, accents.size),
                    ) { Text(stringResource(label), maxLines = 1) }
                }
            }
            if (settings.accentMode == AccentMode.CUSTOM) {
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 56.dp, end = 16.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    items(AccentPresets.size) { i ->
                        val c = AccentPresets[i]
                        val selected = settings.accentColor == c
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable { app.appScope.launch { app.settings.setAccentColor(c) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            SwitchItem(
                Icons.Rounded.Contrast, stringResource(R.string.pure_black), stringResource(R.string.pure_black_desc),
                settings.pureBlack,
            ) { v -> app.appScope.launch { app.settings.setPureBlack(v) } }
            ChipSetting(
                stringResource(R.string.playlist_columns), stringResource(R.string.playlist_columns_desc),
                listOf(1, 2, 3, 4, 5), settings.playlistColumns,
                label = { "$it" },
            ) { v -> app.appScope.launch { app.settings.setPlaylistColumns(v) } }
        }

        Group {
            Item(Icons.Rounded.Language, stringResource(R.string.settings_language), null)
            val activity = context as? android.app.Activity
            val current = org.arcania.ui.common.AppLocale.get(context)
            val labels = mapOf("" to stringResource(R.string.language_system), "es" to "Español", "en" to "English")
            SingleChoiceSegmentedButtonRow(Modifier.padding(start = 56.dp, end = 16.dp, bottom = 12.dp).fillMaxWidth()) {
                org.arcania.ui.common.AppLocale.supported.forEachIndexed { i, lang ->
                    SegmentedButton(
                        selected = current == lang,
                        onClick = { if (activity != null && current != lang) org.arcania.ui.common.AppLocale.set(activity, lang) },
                        shape = SegmentedButtonDefaults.itemShape(i, org.arcania.ui.common.AppLocale.supported.size),
                    ) { Text(labels.getValue(lang), maxLines = 1) }
                }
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
            ChipSetting(
                stringResource(R.string.cache_size), stringResource(R.string.cache_size_desc),
                listOf(256, 512, 1024, 2048, 4096), settings.cacheSizeMb,
                label = { if (it >= 1024) "${it / 1024} GB" else "$it MB" },
            ) { v -> app.appScope.launch { app.settings.setCacheSizeMb(v) } }
            Item(
                Icons.Rounded.Image,
                stringResource(R.string.settings_image_cache),
                if (imageBytes >= 0) stringResource(R.string.settings_cache_desc, Formatter.formatShortFileSize(context, imageBytes)) else "…",
            ) {
                app.appScope.launch {
                    withContext(Dispatchers.IO) { imageCache?.clear() }
                    coil3.SingletonImageLoader.get(context).memoryCache?.clear()
                    imageBytes = withContext(Dispatchers.IO) { imageCache?.size ?: 0L }
                }
            }
            ChipSetting(
                stringResource(R.string.image_cache_size), stringResource(R.string.cache_size_desc),
                listOf(64, 128, 256, 512), settings.imageCacheMb,
                label = { "$it MB" },
            ) { v -> app.appScope.launch { app.settings.setImageCacheMb(v) } }
            ChipSetting(
                stringResource(R.string.prefetch), stringResource(R.string.prefetch_desc),
                listOf(0, 1, 2, 3, 5, 10), settings.prefetchCount,
                label = { if (it == 0) app.context.getString(R.string.off) else "$it" },
            ) { v -> app.appScope.launch { app.settings.setPrefetchCount(v) } }
            ChipSetting(
                stringResource(R.string.server_timeout), stringResource(R.string.server_timeout_desc),
                listOf(10, 20, 30, 60, 120), settings.serverTimeoutSec,
                label = { "$it s" },
            ) { v -> app.appScope.launch { app.settings.setServerTimeoutSec(v) } }
        }

        Group {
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
private fun PalettePicker(selected: ThemePalette, pureBlack: Boolean, onSelect: (ThemePalette) -> Unit) {
    val dark = LocalIsDark.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 56.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        ThemePalette.entries.forEach { p ->
            val c = palettePreview(p, dark, pureBlack)
            val isSelected = p == selected
            Column(
                Modifier.clip(MaterialTheme.shapes.medium).clickable { onSelect(p) }.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(width = 64.dp, height = 80.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(c.background)
                        .border(
                            if (isSelected) 3.dp else 1.dp,
                            if (isSelected) c.accent else MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.shapes.medium,
                        ),
                ) {
                    // Mini mock-up: a card, an accent pill and a highlight dot.
                    Column(Modifier.padding(8.dp)) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.fillMaxWidth().height(28.dp).clip(MaterialTheme.shapes.small).background(c.container),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.foundation.layout.Box(
                                Modifier.size(width = 28.dp, height = 12.dp).clip(CircleShape).background(c.accent),
                            )
                            Spacer(Modifier.width(6.dp))
                            androidx.compose.foundation.layout.Box(Modifier.size(12.dp).clip(CircleShape).background(c.tertiary))
                        }
                    }
                    if (isSelected) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.align(Alignment.BottomEnd).padding(6.dp).size(18.dp).clip(CircleShape).background(c.accent),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Check, null, tint = c.background, modifier = Modifier.size(12.dp)) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(
                        when (p) {
                            ThemePalette.ARCANIA -> R.string.palette_arcania
                            ThemePalette.OCEAN -> R.string.palette_ocean
                            ThemePalette.FOREST -> R.string.palette_forest
                            ThemePalette.EMBER -> R.string.palette_ember
                            ThemePalette.SAKURA -> R.string.palette_sakura
                        }
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ChipSetting(title: String, subtitle: String, options: List<Int>, selected: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { o ->
                FilterChip(selected = selected == o, onClick = { onSelect(o) }, label = { Text(label(o), maxLines = 1) })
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

/** Podcasts: independent of the server, so they get their own section. */
@Composable
private fun PodcastSettings() {
    val context = LocalContext.current
    val app = context.container
    val settings by app.settings.settings.collectAsState()
    var confirmDelete by remember { androidx.compose.runtime.mutableStateOf(false) }
    Text(
        stringResource(R.string.settings_podcasts), style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 32.dp, top = 12.dp, bottom = 2.dp),
    )
    Group {
        SwitchItem(
            Icons.Rounded.Podcasts, stringResource(R.string.podcast_show_tab), stringResource(R.string.podcast_show_tab_desc),
            settings.showPodcasts,
        ) { v -> app.appScope.launch { app.settings.setShowPodcasts(v) } }
        ChipSetting(
            stringResource(R.string.podcast_refresh_interval), stringResource(R.string.podcast_refresh_interval_desc),
            listOf(0, 1, 4, 12, 24), settings.podcastRefreshHours,
            label = { if (it == 0) app.context.getString(R.string.manual) else app.context.getString(R.string.hours_short, it) },
        ) { v -> app.appScope.launch { app.settings.setPodcastRefreshHours(v) } }
        SwitchItem(
            Icons.Rounded.Download, stringResource(R.string.podcast_auto_download), stringResource(R.string.podcast_auto_download_desc),
            settings.podcastAutoDownload,
        ) { v -> app.appScope.launch { app.settings.setPodcastAutoDownload(v) } }
        SwitchItem(
            Icons.Rounded.Wifi, stringResource(R.string.podcast_wifi_only), stringResource(R.string.podcast_wifi_only_desc),
            settings.podcastWifiOnly,
        ) { v -> app.appScope.launch { app.settings.setPodcastWifiOnly(v) } }
        SwitchItem(
            Icons.Rounded.DeleteSweep, stringResource(R.string.podcast_delete_played), stringResource(R.string.podcast_delete_played_desc),
            settings.podcastDeletePlayed,
        ) { v -> app.appScope.launch { app.settings.setPodcastDeletePlayed(v) } }
        SwitchItem(
            Icons.Rounded.Bedtime, stringResource(R.string.sleep_timer_auto), stringResource(R.string.sleep_timer_auto_desc),
            settings.sleepTimerAuto,
        ) { v -> app.appScope.launch { app.settings.setSleepTimerAuto(v) } }
        SwitchItem(
            Icons.Rounded.PowerSettingsNew, stringResource(R.string.sleep_timer_close_app), stringResource(R.string.sleep_timer_close_app_desc),
            settings.sleepTimerCloseApp,
        ) { v -> app.appScope.launch { app.settings.setSleepTimerCloseApp(v) } }
        val bytes by app.podcasts.downloadedBytes.collectAsState(0L)
        Item(
            Icons.Rounded.DownloadDone,
            stringResource(R.string.downloads),
            stringResource(R.string.podcast_downloads_used, Formatter.formatShortFileSize(context, bytes)),
        ) { if (bytes > 0) confirmDelete = true }
    }
    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text(stringResource(R.string.podcast_delete_downloads_confirm)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmDelete = false
                    app.appScope.launch { app.podcasts.removeAllDownloads() }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
