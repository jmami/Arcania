package org.arcania

import android.app.Application
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import org.arcania.data.Downloads
import org.arcania.data.LibraryRepository
import org.arcania.data.NetworkMonitor
import org.arcania.data.RadioRepository
import org.arcania.data.SettingsRepository
import org.arcania.data.SyncManager
import org.arcania.data.ServerMonitor
import org.arcania.data.db.ArcaniaDatabase
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arcania.data.api.SubsonicClient
import org.arcania.playback.PlayerConnection
import java.io.File
import java.util.concurrent.TimeUnit

class ArcaniaApp : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(org.arcania.ui.common.AppLocale.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                // Own dispatcher: on the shared one, audio streams hold most of the 5-per-host
                // slots for whole tracks and covers queue behind them.
                val images by lazy {
                    container.http.newBuilder()
                        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 16 })
                        .build()
                }
                add(OkHttpNetworkFetcherFactory(callFactory = { images }))
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("artwork"))
                    .maxSizeBytes(container.settings.current.imageCacheMb.toLong() * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()
}

val Context.container: AppContainer get() = (applicationContext as ArcaniaApp).container

/** Hand-rolled dependency container: small app, no DI framework needed. */
@OptIn(UnstableApi::class)
class AppContainer(val context: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsRepository(context, appScope)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val api = SubsonicClient(
        http = http,
        credentials = { settings.current.credentials },
        folders = { settings.current.selectedFolders },
        maxBitRate = { settings.current.maxBitRate },
    )

    val mediaCache: SimpleCache by lazy {
        SimpleCache(
            File(context.cacheDir, "media"),
            LeastRecentlyUsedCacheEvictor(settings.current.cacheSizeMb.toLong() * 1024 * 1024),
            StandaloneDatabaseProvider(context),
        )
    }

    val db = ArcaniaDatabase.create(context)
    val network = NetworkMonitor(context)
    val library = LibraryRepository(db, api, settings, network, appScope)
    val downloads = Downloads(context, db, appScope)
    val radios = RadioRepository(db, api, settings, network)
    val sync = SyncManager(db, api, settings, library, downloads, radios)
    val podcasts = org.arcania.data.podcast.PodcastRepository(context, db, http, settings, appScope)
    val youtube = org.arcania.data.youtube.YouTubeRepository(http)

    val player = PlayerConnection(context, appScope)
    val sleepTimer = org.arcania.playback.SleepTimer()
    val server = ServerMonitor(api, settings, network, appScope).also { m ->
        m.onBack = { appScope.launch { player.retryAfterOutage() } }
        m.onDown = { appScope.launch { player.pauseForOutage() } }
    }

    init {
        // Sync on login and keep a periodic sync scheduled; wipe local data on logout.
        appScope.launch(Dispatchers.IO) {
            settings.settings.map { it.credentials }.distinctUntilChanged().collect { creds ->
                if (creds != null) {
                    SyncManager.schedule(context)
                    // Sync on login, and at start-up if the last one is over 15 minutes old.
                    // It is a light pass unless the server scanned since the last full one.
                    val stale = System.currentTimeMillis() - settings.current.lastSync > 15 * 60_000L
                    val unindexed = db.songs().countUnindexed() > 0
                    if (stale || unindexed) {
                        appScope.launch(Dispatchers.IO) { sync.sync(full = unindexed) }
                    }
                } else {
                    SyncManager.cancel(context)
                    withContext(Dispatchers.IO) {
                        downloads.removeAll()
                        // Podcasts do not depend on the server: keep them.
                        db.reset().clearLibrary()
                    }
                }
            }
        }
        // Podcasts: keep the periodic refresh in line with the setting, and refresh
        // at start-up when the feeds have not been checked for a while.
        appScope.launch {
            settings.settings.map { it.podcastRefreshHours }.distinctUntilChanged().collect { hours ->
                org.arcania.data.podcast.PodcastWork.scheduleRefresh(context, hours)
            }
        }
        appScope.launch(Dispatchers.IO) {
            val hours = settings.current.podcastRefreshHours
            val last = db.podcasts().subscribedNow().minOfOrNull { it.lastRefresh } ?: return@launch
            if (hours > 0 && System.currentTimeMillis() - last > hours * 3600_000L) podcasts.refreshAll()
        }
        // Coming back online: push queued favourites/plays.
        appScope.launch(Dispatchers.IO) {
            network.online.collect { online -> if (online && settings.current.credentials != null) { library.flushPending(); radios.sync() } }
        }
    }

    /** Marks a song/album/artist as favourite everywhere (UI, local DB, server). */
    fun setStarred(id: String, starred: Boolean, kind: org.arcania.data.api.StarKind = org.arcania.data.api.StarKind.SONG) {
        overrideStar(id, starred)
        appScope.launch { library.setStarred(id, starred, kind) }
    }

    /** Local overrides of the "starred" flag so every screen reflects a toggle instantly. */
    private val _starOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val starOverrides: StateFlow<Map<String, Boolean>> = _starOverrides
    fun overrideStar(id: String, starred: Boolean) = _starOverrides.update { it + (id to starred) }

    /** One-shot messages shown as snackbars by the main scaffold. */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages
    fun toast(message: String) { _messages.tryEmit(message) }

    /**
     * The instant mix being generated, if any: its seed's label (song title, album,
     * artist, playlist…). Only one runs at a time; the mix buttons show a spinner
     * while it is set and pressing one again cancels it.
     */
    private val _mixInProgress = MutableStateFlow<String?>(null)
    val mixInProgress: StateFlow<String?> = _mixInProgress
    private var mixJob: kotlinx.coroutines.Job? = null

    /** Cancels the mix being generated, if any. Returns whether there was one. */
    fun cancelInstantMix(): Boolean {
        val job = mixJob?.takeIf { it.isActive } ?: return false
        val label = _mixInProgress.value
        job.cancel()
        mixJob = null
        _mixInProgress.value = null
        if (label != null) toast(context.getString(R.string.instant_mix_cancelled, label))
        return true
    }

    /**
     * Runs [build] as the single instant mix in progress; a second request while one
     * is running cancels it instead of starting another.
     */
    private fun runInstantMix(label: String, build: suspend () -> Int?) {
        if (cancelInstantMix()) return
        _mixInProgress.value = label
        toast(context.getString(R.string.instant_mix_generating, label))
        lateinit var job: kotlinx.coroutines.Job
        job = appScope.launch {
            try {
                val size = build()
                if (size != null) toast(context.getString(R.string.instant_mix_started, label, size))
            } finally {
                if (mixJob === job) { mixJob = null; _mixInProgress.value = null }
            }
        }
        mixJob = job
    }

    /** Builds an instant mix around [song] and plays it (see [PlayerConnection.playMix]). */
    fun instantMix(song: org.arcania.data.api.Song) = runInstantMix(song.title) {
        val mix = withContext(Dispatchers.IO) { library.instantMix(song, settings.current.instantMix) }
        player.playMix(song, mix, context.getString(R.string.instant_mix_of, song.title))
        mix.size
    }

    /**
     * Instant mix seeded by every song of a collection (album, artist, playlist…), played
     * after it. [songs] may load lazily; loading counts as part of the generation.
     */
    fun instantMix(songs: suspend () -> List<org.arcania.data.api.Song>, title: String) = runInstantMix(title) {
        val seeds = songs()
        if (seeds.isEmpty()) return@runInstantMix null
        val mix = withContext(Dispatchers.IO) { library.instantMix(seeds, settings.current.instantMix) }
        player.playCollectionMix(seeds, mix, context.getString(R.string.instant_mix_of, title))
        mix.size
    }
}
