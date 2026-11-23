package org.arcania.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.dataStore by preferencesDataStore(name = "settings")

/**
 * Credentials are stored as a Subsonic token (md5(password + salt)) plus its salt,
 * so the clear-text password never touches the disk.
 */
data class ServerCredentials(
    val baseUrl: String,
    val username: String,
    val token: String,
    val salt: String,
)

enum class ThemeMode { SYSTEM, DARK, LIGHT }

/** Where the accent colour comes from. */
enum class AccentMode { PALETTE, ARTWORK, SYSTEM, CUSTOM }

/** Predefined colour palettes: background tones plus a signature accent. */
enum class ThemePalette { ARCANIA, OCEAN, FOREST, EMBER, SAKURA }

data class AppSettings(
    val credentials: ServerCredentials? = null,
    /** Empty set means "all libraries". */
    val selectedFolders: Set<String> = emptySet(),
    /** 0 = original quality. */
    val maxBitRate: Int = 0,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = true,
    /** User forced offline mode: only downloaded content is shown. */
    val offlineMode: Boolean = false,
    /** Append similar songs when the queue runs out. */
    val autoplay: Boolean = true,
    val lastSync: Long = 0,
    val accentMode: AccentMode = AccentMode.ARTWORK,
    val accentColor: Int = 0xFF8B6DFF.toInt(),
    /** True black background for OLED screens (dark theme only). */
    val pureBlack: Boolean = false,
    val palette: ThemePalette = ThemePalette.ARCANIA,
    /** How many upcoming queue songs are cached ahead of time (0 = off). */
    val prefetchCount: Int = 2,
    /** Streaming cache size in MB; applied on the next app start. */
    val cacheSizeMb: Int = 1024,
    /** Artwork disk cache size in MB; applied on the next app start. */
    val imageCacheMb: Int = 128,
    /** Seconds a track may stay loading before the server is reported unreachable. */
    val serverTimeoutSec: Int = 30,
    /** What an instant mix is built from (see [MixCriterion]). */
    val instantMix: Set<MixCriterion> = MixCriterion.entries.toSet(),
    /** Server scan stamp seen by the last full sync; unchanged means the library did not change. */
    val libraryFingerprint: String = "",
    val lastFullSync: Long = 0,
    val playbackSpeed: Float = 1f,
    /** Last known admin role of the user (admins can manage server radio stations). */
    val isAdmin: Boolean = false,
    /** Playlist covers per row in portrait; landscape keeps the same cover size. */
    val playlistColumns: Int = 2,
    /** Start playing when Bluetooth headphones or a speaker connect. */
    val playOnBluetooth: Boolean = false,
    /** Show the Podcasts tab in the bottom bar. */
    val showPodcasts: Boolean = true,
    /** Hours between automatic feed refreshes (0 = only by hand). */
    val podcastRefreshHours: Int = 12,
    /** Download new episodes of subscriptions automatically. */
    val podcastAutoDownload: Boolean = false,
    /** Episode downloads only on unmetered (Wi-Fi) networks. */
    val podcastWifiOnly: Boolean = true,
    /** Delete an episode's download once it has been listened to. */
    val podcastDeletePlayed: Boolean = false,
    /** Playback speed for podcasts, kept apart from the music one. */
    val podcastSpeed: Float = 1f,
    /** Last sleep timer length picked, offered again next time. */
    val sleepTimerMinutes: Int = 30,
    /** Start the sleep timer by itself when a podcast plays at night (22:00-8:00). */
    val sleepTimerAuto: Boolean = false,
    /** When the timer runs out at night, close the app so a headset button or Bluetooth can't restart playback. */
    val sleepTimerCloseApp: Boolean = false,
    /** When the timer last closed the app for the night (0 = never). */
    val sleepClosedAt: Long = 0,
)

class SettingsRepository(private val context: Context, scope: CoroutineScope) {

    private object Keys {
        val url = stringPreferencesKey("server_url")
        val user = stringPreferencesKey("username")
        val token = stringPreferencesKey("token")
        val salt = stringPreferencesKey("salt")
        val folders = stringSetPreferencesKey("music_folders")
        val bitrate = intPreferencesKey("max_bitrate")
        val theme = stringPreferencesKey("theme")
        val dynamic = booleanPreferencesKey("dynamic_color")
        val offline = booleanPreferencesKey("offline_mode")
        val autoplay = booleanPreferencesKey("autoplay")
        val lastSync = androidx.datastore.preferences.core.longPreferencesKey("last_sync")
        /** URL, user, token and salt encrypted together with [CryptoBox]. */
        val credentials = stringPreferencesKey("credentials_enc")
        val accentMode = stringPreferencesKey("accent_mode")
        val accentColor = intPreferencesKey("accent_color")
        val pureBlack = booleanPreferencesKey("pure_black")
        val palette = stringPreferencesKey("theme_palette")
        val prefetch = intPreferencesKey("prefetch_count")
        val cacheSize = intPreferencesKey("cache_size_mb")
        val imageCache = intPreferencesKey("image_cache_mb")
        val serverTimeout = intPreferencesKey("server_timeout_sec")
        val instantMix = stringSetPreferencesKey("instant_mix")
        val fingerprint = stringPreferencesKey("library_fingerprint")
        val lastFullSync = androidx.datastore.preferences.core.longPreferencesKey("last_full_sync")
        val speed = androidx.datastore.preferences.core.floatPreferencesKey("playback_speed")
        val admin = booleanPreferencesKey("is_admin")
        val playlistColumns = intPreferencesKey("playlist_columns")
        val playOnBluetooth = booleanPreferencesKey("play_on_bluetooth")
        val showPodcasts = booleanPreferencesKey("show_podcasts")
        val podcastRefresh = intPreferencesKey("podcast_refresh_hours")
        val podcastAutoDownload = booleanPreferencesKey("podcast_auto_download")
        val podcastWifiOnly = booleanPreferencesKey("podcast_wifi_only")
        val podcastDeletePlayed = booleanPreferencesKey("podcast_delete_played")
        val podcastSpeed = androidx.datastore.preferences.core.floatPreferencesKey("podcast_speed")
        val sleepTimerMinutes = intPreferencesKey("sleep_timer_minutes")
        val sleepTimerAuto = booleanPreferencesKey("sleep_timer_auto")
        val sleepTimerCloseApp = booleanPreferencesKey("sleep_timer_close_app")
        val sleepClosedAt = androidx.datastore.preferences.core.longPreferencesKey("sleep_closed_at")
    }

    private fun encode(c: ServerCredentials) = CryptoBox.encrypt(listOf(c.baseUrl, c.username, c.token, c.salt).joinToString("\n"))

    private fun decode(value: String): ServerCredentials? =
        CryptoBox.decrypt(value)?.split("\n")?.takeIf { it.size == 4 }?.let { ServerCredentials(it[0], it[1], it[2], it[3]) }

    /** Credentials written by older versions in clear text. */
    private fun Preferences.legacyCredentials(): ServerCredentials? {
        val url = this[Keys.url] ?: return null
        val user = this[Keys.user] ?: return null
        val token = this[Keys.token] ?: return null
        val salt = this[Keys.salt] ?: return null
        return ServerCredentials(url, user, token, salt)
    }

    private fun Preferences.toSettings(): AppSettings {
        val creds = this[Keys.credentials]?.let { decode(it) } ?: legacyCredentials()
        return AppSettings(
            credentials = creds,
            selectedFolders = this[Keys.folders] ?: emptySet(),
            maxBitRate = this[Keys.bitrate] ?: 0,
            themeMode = this[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            dynamicColor = this[Keys.dynamic] ?: true,
            offlineMode = this[Keys.offline] ?: false,
            autoplay = this[Keys.autoplay] ?: true,
            lastSync = this[Keys.lastSync] ?: 0,
            accentMode = this[Keys.accentMode]?.let { runCatching { AccentMode.valueOf(it) }.getOrNull() }
                ?: if (this[Keys.dynamic] == false) AccentMode.CUSTOM else AccentMode.ARTWORK,
            accentColor = this[Keys.accentColor] ?: 0xFF8B6DFF.toInt(),
            pureBlack = this[Keys.pureBlack] ?: false,
            palette = this[Keys.palette]?.let { runCatching { ThemePalette.valueOf(it) }.getOrNull() } ?: ThemePalette.ARCANIA,
            prefetchCount = this[Keys.prefetch] ?: 2,
            cacheSizeMb = this[Keys.cacheSize] ?: 1024,
            imageCacheMb = this[Keys.imageCache] ?: 128,
            serverTimeoutSec = this[Keys.serverTimeout] ?: 30,
            instantMix = this[Keys.instantMix]
                ?.mapNotNull { n -> MixCriterion.entries.firstOrNull { it.name == n } }?.toSet()
                ?.takeIf { it.isNotEmpty() } ?: MixCriterion.entries.toSet(),
            libraryFingerprint = this[Keys.fingerprint] ?: "",
            lastFullSync = this[Keys.lastFullSync] ?: 0,
            playbackSpeed = this[Keys.speed] ?: 1f,
            isAdmin = this[Keys.admin] ?: false,
            playlistColumns = this[Keys.playlistColumns] ?: 2,
            playOnBluetooth = this[Keys.playOnBluetooth] ?: false,
            showPodcasts = this[Keys.showPodcasts] ?: true,
            podcastRefreshHours = this[Keys.podcastRefresh] ?: 12,
            podcastAutoDownload = this[Keys.podcastAutoDownload] ?: false,
            podcastWifiOnly = this[Keys.podcastWifiOnly] ?: true,
            podcastDeletePlayed = this[Keys.podcastDeletePlayed] ?: false,
            podcastSpeed = this[Keys.podcastSpeed] ?: 1f,
            sleepTimerMinutes = this[Keys.sleepTimerMinutes] ?: 30,
            sleepTimerAuto = this[Keys.sleepTimerAuto] ?: false,
            sleepTimerCloseApp = this[Keys.sleepTimerCloseApp] ?: false,
            sleepClosedAt = this[Keys.sleepClosedAt] ?: 0L,
        )
    }

    /** Read synchronously once at start-up so the first frame already knows if we're logged in. */
    private val initial: AppSettings = runBlocking { context.dataStore.data.first().toSettings() }

    val settings: StateFlow<AppSettings> = context.dataStore.data
        .map { it.toSettings() }
        .stateIn(scope, SharingStarted.Eagerly, initial)

    val current: AppSettings get() = settings.value

    suspend fun saveCredentials(creds: ServerCredentials) {
        context.dataStore.edit {
            it[Keys.credentials] = encode(creds)
            it.remove(Keys.url); it.remove(Keys.user); it.remove(Keys.token); it.remove(Keys.salt)
            it.remove(Keys.folders)
        }
    }

    init {
        // One-time migration: encrypt credentials stored in clear text by older builds.
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            context.dataStore.edit { prefs ->
                val legacy = prefs.legacyCredentials() ?: return@edit
                prefs[Keys.credentials] = encode(legacy)
                prefs.remove(Keys.url); prefs.remove(Keys.user); prefs.remove(Keys.token); prefs.remove(Keys.salt)
            }
        }
    }

    suspend fun logout() {
        context.dataStore.edit {
            it.remove(Keys.url); it.remove(Keys.user); it.remove(Keys.token); it.remove(Keys.salt)
            it.remove(Keys.credentials)
            it.remove(Keys.folders)
            it.remove(Keys.lastSync)
            it.remove(Keys.fingerprint)
            it.remove(Keys.lastFullSync)
            it.remove(Keys.offline)
        }
    }

    suspend fun setSelectedFolders(ids: Set<String>) =
        context.dataStore.edit { it[Keys.folders] = ids }

    suspend fun setMaxBitRate(value: Int) = context.dataStore.edit { it[Keys.bitrate] = value }
    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.theme] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = context.dataStore.edit { it[Keys.dynamic] = enabled }
    suspend fun setOfflineMode(enabled: Boolean) = context.dataStore.edit { it[Keys.offline] = enabled }
    suspend fun setAutoplay(enabled: Boolean) = context.dataStore.edit { it[Keys.autoplay] = enabled }
    suspend fun setAccentMode(mode: AccentMode) = context.dataStore.edit { it[Keys.accentMode] = mode.name }
    suspend fun setAccentColor(color: Int) = context.dataStore.edit { it[Keys.accentColor] = color }
    suspend fun setPureBlack(enabled: Boolean) = context.dataStore.edit { it[Keys.pureBlack] = enabled }
    suspend fun setPalette(palette: ThemePalette) = context.dataStore.edit { it[Keys.palette] = palette.name }
    suspend fun setPrefetchCount(count: Int) = context.dataStore.edit { it[Keys.prefetch] = count }
    suspend fun setCacheSizeMb(mb: Int) = context.dataStore.edit { it[Keys.cacheSize] = mb }
    suspend fun setImageCacheMb(mb: Int) = context.dataStore.edit { it[Keys.imageCache] = mb }
    suspend fun setInstantMix(criteria: Set<MixCriterion>) =
        context.dataStore.edit { it[Keys.instantMix] = criteria.map { c -> c.name }.toSet() }
    suspend fun setServerTimeoutSec(sec: Int) = context.dataStore.edit { it[Keys.serverTimeout] = sec }
    suspend fun setPlaybackSpeed(speed: Float) = context.dataStore.edit { it[Keys.speed] = speed }
    suspend fun setPlayOnBluetooth(enabled: Boolean) = context.dataStore.edit { it[Keys.playOnBluetooth] = enabled }
    suspend fun setShowPodcasts(v: Boolean) = context.dataStore.edit { it[Keys.showPodcasts] = v }
    suspend fun setPodcastRefreshHours(h: Int) = context.dataStore.edit { it[Keys.podcastRefresh] = h }
    suspend fun setPodcastAutoDownload(v: Boolean) = context.dataStore.edit { it[Keys.podcastAutoDownload] = v }
    suspend fun setPodcastWifiOnly(v: Boolean) = context.dataStore.edit { it[Keys.podcastWifiOnly] = v }
    suspend fun setPodcastDeletePlayed(v: Boolean) = context.dataStore.edit { it[Keys.podcastDeletePlayed] = v }
    suspend fun setPodcastSpeed(speed: Float) = context.dataStore.edit { it[Keys.podcastSpeed] = speed }
    suspend fun setSleepTimerMinutes(m: Int) = context.dataStore.edit { it[Keys.sleepTimerMinutes] = m }
    suspend fun setSleepTimerAuto(v: Boolean) = context.dataStore.edit { it[Keys.sleepTimerAuto] = v }
    suspend fun setSleepTimerCloseApp(v: Boolean) = context.dataStore.edit { it[Keys.sleepTimerCloseApp] = v }
    suspend fun setSleepClosedAt(t: Long) = context.dataStore.edit { it[Keys.sleepClosedAt] = t }
    suspend fun setPlaylistColumns(n: Int) = context.dataStore.edit { it[Keys.playlistColumns] = n }
    suspend fun setAdmin(admin: Boolean) = context.dataStore.edit { it[Keys.admin] = admin }
    suspend fun setLastSync(time: Long) = context.dataStore.edit { it[Keys.lastSync] = time }
    suspend fun setFullSync(fingerprint: String, time: Long) = context.dataStore.edit {
        it[Keys.fingerprint] = fingerprint; it[Keys.lastFullSync] = time
    }
}

/** Ingredients of an instant mix; songs matching more of them are favoured. */
enum class MixCriterion { ARTIST, GENRE, YEAR, SIMILAR }
