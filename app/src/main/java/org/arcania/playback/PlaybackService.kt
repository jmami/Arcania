package org.arcania.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arcania.R
import org.arcania.container
import org.arcania.ui.MainActivity
import kotlin.time.Duration.Companion.milliseconds

/**
 * Hosts the ExoPlayer instance and the MediaSession. Media3 takes care of the
 * foreground notification, lock-screen controls, Bluetooth / headset buttons
 * and audio focus.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    companion object {
        private const val TAG = "ArcaniaPlayback"
        const val SEEK_BACK_MS = 10_000L
        const val SEEK_FORWARD_MS = 30_000L
        /** A podcast loading for this long without progress is reloaded. */
        const val STALL_TIMEOUT_MS = 20_000L
        const val MAX_STALL_RETRIES = 3
    }

    private var session: MediaSession? = null
    private lateinit var exo: ExoPlayer
    private lateinit var player: ShufflingPlayer
    private lateinit var cacheFactory: CacheDataSource.Factory
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var queueStore: QueueStore
    private var restoring = false
    /** Set while the current radio item is swapped for one with a new ICY title. */
    private var icyUpdate = false

    // Scrobbling bookkeeping
    private var scrobbleId: String? = null
    private var playedMs = 0L
    private var scrobbled = false
    private var tickJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val container = container
        queueStore = QueueStore(this)

        // Remote streams go through the on-disk cache; downloaded songs are
        // swapped for their local file before anything is opened.
        cacheFactory = CacheDataSource.Factory()
            .setCache(container.mediaCache)
            .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(container.http))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val downloads = container.downloads
        val http = container.http
        // Internet radio skips the cache (a live stream never ends).
        val routed = RadioRoutingDataSource.Factory(cacheFactory, OkHttpDataSource.Factory(http))
        val dataSource = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, routed)) { spec ->
            val key = spec.key
            if (key != null && key.isRadioId) return@Factory spec.withUri(resolveRadioPlaylist(http, spec.uri))
            val video = key?.youtubeVideoId
            if (video != null) {
                val request = container.youtube.playbackRequest(container.youtube.audioUrl(video))
                return@Factory spec.buildUpon()
                    .setUri(request.url)
                    .setHttpRequestHeaders(spec.httpRequestHeaders + request.headers)
                    .apply { request.postBody?.let { setHttpMethod(DataSpec.HTTP_METHOD_POST).setHttpBody(it) } }
                    .build()
            }
            val episode = key?.episodeId
            if (episode != null) {
                val file = container.podcasts.localPath(episode)
                return@Factory if (file != null) spec.withUri(android.net.Uri.fromFile(java.io.File(file))) else spec
            }
            val local = key?.let { downloads.localPath(it) }
            if (local != null) spec.withUri(android.net.Uri.fromFile(java.io.File(local))) else spec
        }

        exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // Podcast transport: back 10 s, forward 30 s.
            .setSeekBackIncrementMs(SEEK_BACK_MS)
            .setSeekForwardIncrementMs(SEEK_FORWARD_MS)
            .build()
        player = ShufflingPlayer(exo)
        player.addListener(PlayerListener())
        exo.playbackParameters = PlaybackParameters(container.settings.current.playbackSpeed)
        exo.addListener(object : Player.Listener {
            // "What's on air" for internet radio, from the stream's ICY metadata.
            override fun onMetadata(metadata: androidx.media3.common.Metadata) {
                val icy = (0 until metadata.length()).map { metadata[it] }
                    .filterIsInstance<androidx.media3.extractor.metadata.icy.IcyInfo>().lastOrNull() ?: return
                val index = exo.currentMediaItemIndex
                val item = exo.currentMediaItem?.takeIf { it.isRadio } ?: return
                val updated = item.withStreamTitle(icy.title)
                if (updated === item) return
                icyUpdate = true
                try { exo.replaceMediaItem(index, updated) } finally { icyUpdate = false }
            }
        })

        val activityIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(activityIntent)
            .setCallback(SessionCallback())
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            }
        )

        restoreQueue()
        watchBluetooth()
        watchSleepTimer()
    }

    // ------------------------------------------------------------------ bluetooth auto-play

    private val audioManager by lazy { getSystemService(android.media.AudioManager::class.java) }
    /** Output devices already connected, so only new ones trigger playback. */
    private val knownOutputs = mutableSetOf<Int>()
    private var bluetoothJob: Job? = null

    private val deviceCallback = object : android.media.AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>) {
            val fresh = added.filter { it.isSink && it.id !in knownOutputs }
            knownOutputs += added.filter { it.isSink }.map { it.id }
            if (fresh.any { it.isBluetoothAudio() }) onBluetoothConnected()
        }

        override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>) {
            knownOutputs -= removed.map { it.id }.toSet()
        }
    }

    private fun watchBluetooth() {
        // Registering reports every device already there: seed them so they are ignored.
        knownOutputs += audioManager.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).map { it.id }
        audioManager.registerAudioDeviceCallback(deviceCallback, android.os.Handler(mainLooper))
    }

    private fun android.media.AudioDeviceInfo.isBluetoothAudio(): Boolean = when (type) {
        // SCO is the phone-call profile: not a reason to start music.
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> true
        else -> android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            (type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET || type == android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }

    private fun onBluetoothConnected() {
        if (!container.settings.current.playOnBluetooth || closedTonight) return
        bluetoothJob?.cancel()
        bluetoothJob = scope.launch {
            // Give the system a moment to route audio to the headphones, so the
            // first notes do not come out of the phone speaker.
            delay(1500.milliseconds)
            if (player.mediaItemCount == 0 || player.isPlaying) return@launch
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
            player.play()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveEpisodePosition()
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            saveQueue()
            stopSelf()
        }
    }

    override fun onDestroy() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        saveEpisodePosition()
        saveQueue()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ queue persistence

    private fun restoreQueue() {
        scope.launch {
            val saved = queueStore.load() ?: return@launch
            if (player.mediaItemCount > 0 || saved.songs.isEmpty()) return@launch
            val items = saved.toMediaItems()
            restoring = true
            exo.repeatMode = saved.repeatMode
            exo.setMediaItems(items, saved.index.coerceIn(0, items.lastIndex), saved.positionMs)
            if (saved.shuffle) player.restoreShuffle(saved.original ?: items.indices.toList())
            // A live stream would start downloading right away: radio waits for play.
            if (exo.currentMediaItem?.isRadio != true) exo.prepare()
            restoring = false
        }
    }

    /** Rebuilds a saved queue; radio stations are stored next to the songs. */
    private fun SavedQueue.toMediaItems(): List<MediaItem> {
        val api = container.api
        val stations = radios.associateBy { RADIO_ID_PREFIX + it.id }
        val podcastEpisodes = episodes.associateBy { PODCAST_ID_PREFIX + it.id }
        val youtube = videos.associateBy { YOUTUBE_ID_PREFIX + it.id }
        return songs.mapNotNull { song ->
            when {
                song.id.isRadioId -> stations[song.id]?.toMediaItem()
                song.id.isPodcastId -> podcastEpisodes[song.id]?.toMediaItem()
                song.id.isYoutubeId -> youtube[song.id]?.toMediaItem()
                else -> song.toMediaItem(api)
            }
        }.let { items ->
            val auto = auto.toSet()
            // Indices only line up when no saved station went missing.
            if (auto.isEmpty() || items.size != songs.size) items
            else items.mapIndexed { i, item -> if (i in auto) item.markedAuto() else item }
        }
    }

    private fun saveQueue() {
        if (restoring || !::player.isInitialized || player.reordering) return
        val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        queueStore.save(
            SavedQueue(
                songs = items.map { it.toSong() },
                radios = items.filter { it.isRadio }.map { it.toRadioStation() }.distinctBy { it.id },
                index = player.currentMediaItemIndex,
                positionMs = player.currentPosition,
                shuffle = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
                original = player.originalPositions(),
                auto = items.indices.filter { items[it].isAuto },
                episodes = items.mapNotNull { it.toSavedEpisode() }.distinctBy { it.id },
                videos = items.mapNotNull { it.toYouTubeVideo() }.distinctBy { it.id },
            )
        )
    }

    // ------------------------------------------------------------------ prefetch

    private var prefetchJob: Job? = null

    /**
     * Caches the next N songs of the queue in full (N is a setting), so skipping
     * ahead is instant and short network drops go unnoticed. Downloaded songs
     * are skipped. Runs a couple of seconds after a track change so the current
     * song gets the bandwidth first.
     */
    private fun schedulePrefetch() {
        if (player.reordering) return
        prefetchJob?.cancel()
        val count = container.settings.current.prefetchCount
        if (count <= 0 || container.library.filter.value.offline) return
        val cur = player.currentMediaItemIndex
        val upcoming = (1..count).map { cur + it }.filter { it < player.mediaItemCount }.map { player.getMediaItemAt(it) }
        if (upcoming.isEmpty()) return
        prefetchJob = scope.launch {
            delay(3000.milliseconds)
            withContext(Dispatchers.IO) {
                for (item in upcoming) {
                    if (!isActive) break
                    if (item.isRadio || item.isPodcast || item.isYoutube || container.downloads.localPath(item.mediaId) != null) continue
                    val uri = item.localConfiguration?.uri ?: continue
                    val spec = DataSpec.Builder().setUri(uri).setKey(item.mediaId).build()
                    // If the player already has this song open its cache span is locked and
                    // a read here would not be cached: leave it to the player.
                    val cache = container.mediaCache
                    val probe = runCatching { cache.startReadWriteNonBlocking(item.mediaId, 0, C.LENGTH_UNSET.toLong()) }.getOrNull()
                    if (probe == null) continue
                    if (!probe.isCached) cache.releaseHoleSpan(probe)

                    // Reading through CacheDataSource writes the stream into the cache.
                    val source = cacheFactory.createDataSource()
                    val result = runCatching {
                        var total = 0L
                        try {
                            source.open(spec)
                            val buffer = ByteArray(64 * 1024)
                            while (isActive) {
                                val n = source.read(buffer, 0, buffer.size)
                                if (n == C.RESULT_END_OF_INPUT) break
                                total += n
                            }
                        } finally {
                            source.close()
                        }
                        total
                    }
                    result.onFailure { android.util.Log.w(TAG, "prefetch failed for ${item.mediaId}: $it") }
                }
            }
        }
    }

    // ------------------------------------------------------------------ scrobbling

    private fun startTicking() {
        tickJob?.cancel()
        tickJob = scope.launch {
            var sinceSave = 0
            var sinceEpisodeSave = 0
            while (isActive) {
                delay(1000.milliseconds)
                if (player.isPlaying) {
                    playedMs += 1000
                    maybeScrobble()
                }
                if (player.isPlaying && ++sinceSave >= 15) { sinceSave = 0; saveQueue() }
                // Also while loading or paused: only a changed position is written.
                trackEpisodePosition()
                if (++sinceEpisodeSave >= 5) { sinceEpisodeSave = 0; saveEpisodePosition() }
            }
        }
    }

    private fun maybeScrobble() {
        val id = scrobbleId ?: return
        if (scrobbled) return
        val duration = player.duration.takeIf { it > 0 } ?: return
        // Played time is wall-clock, so a faster speed counts proportionally more.
        if (playedMs * player.playbackParameters.speed >= minOf(duration / 2, 4 * 60_000L)) {
            scrobbled = true
            scope.launch { container.library.recordPlay(id) }
        }
    }

    private fun onNewTrack(item: MediaItem?) {
        applySpeed(item)
        if (player.isPlaying) maybeAutoSleepTimer()
        updateButtons(item)
        // Only songs from the server are scrobbled.
        if (item?.isRadio == true || item?.isPodcast == true || item?.isYoutube == true) { scrobbleId = null; return }
        scrobbleId = item?.mediaId
        playedMs = 0
        scrobbled = false
        item?.mediaId?.let { id -> scope.launch { container.library.nowPlaying(id) } }
    }

    /** What the current speed belongs to: live radio always plays at 1×, podcasts keep their own speed. */
    private enum class SpeedKind { MUSIC, RADIO, PODCAST }
    private var speedKind = SpeedKind.MUSIC
    private var applyingSpeed = false

    private fun kindOf(item: MediaItem?) = when {
        item?.isRadio == true -> SpeedKind.RADIO
        item?.isPodcast == true -> SpeedKind.PODCAST
        else -> SpeedKind.MUSIC
    }

    /** Every new track gets the speed saved for its kind, whatever was playing before. */
    private fun applySpeed(item: MediaItem?) {
        val kind = kindOf(item)
        speedKind = kind
        val s = container.settings.current
        val speed = when (kind) { SpeedKind.RADIO -> 1f; SpeedKind.PODCAST -> s.podcastSpeed; SpeedKind.MUSIC -> s.playbackSpeed }
        if (exo.playbackParameters.speed == speed) return
        applyingSpeed = true
        try { exo.playbackParameters = PlaybackParameters(speed) } finally { applyingSpeed = false }
    }

    // ------------------------------------------------------------------ sleep timer

    /** Counts the timer down while playing, fades out over its last seconds and pauses. */
    private fun watchSleepTimer() {
        val timer = container.sleepTimer
        scope.launch {
            timer.remaining.map { it != null }.distinctUntilChanged().collectLatest { active ->
                if (!active) { exo.volume = 1f; return@collectLatest }
                var last = android.os.SystemClock.elapsedRealtime()
                while (true) {
                    delay(250.milliseconds)
                    val now = android.os.SystemClock.elapsedRealtime()
                    val elapsed = now - last
                    last = now
                    if (!player.isPlaying) continue
                    val left = timer.consume(elapsed) ?: break
                    exo.volume = (left.toFloat() / SleepTimer.FADE_MS).coerceIn(0f, 1f)
                    if (left == 0L) {
                        player.pause()
                        exo.volume = 1f
                        timer.finished()
                        if (container.settings.current.sleepTimerCloseApp && SleepTimer.isNight()) closeForTheNight()
                        break
                    }
                }
            }
        }
    }

    /**
     * Ends the session after the timer ran out at night: the queue and position are
     * saved, open screens close and the service stops, so a headset button or a
     * Bluetooth reconnection can't start playing again while the user sleeps.
     */
    private fun closeForTheNight() {
        saveEpisodePosition()
        saveQueue()
        scope.launch { container.settings.setSleepClosedAt(System.currentTimeMillis()) }
        container.sleepTimer.requestClose()
        pauseAllPlayersAndStopSelf()
    }

    private val closedTonight get() = SleepTimer.closedTonight(container.settings.current.sleepClosedAt)

    /** At night, a podcast starting to play arms the timer by itself (if the user wants that). */
    private fun maybeAutoSleepTimer() {
        if (player.currentMediaItem?.isPodcast != true || !player.playWhenReady) return
        val s = container.settings.current
        if (!s.sleepTimerAuto) return
        if (container.sleepTimer.maybeAutoStart(s.sleepTimerMinutes)) {
            android.widget.Toast.makeText(
                this, getString(R.string.sleep_timer_auto_started, s.sleepTimerMinutes), android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    // ------------------------------------------------------------------ podcasts

    /** The episode being played, with the last position seen (saved when it changes). */
    private var trackedEpisode: Long? = null
    private var trackedPosition = 0L
    private var trackedDuration = 0L
    /**
     * Whether [trackedPosition] can be trusted: false from a transition until the
     * episode has been moved to its saved position, so an episode left while it
     * was still loading keeps the position it had instead of being reset to 0.
     */
    private var trackedResolved = false
    private var lastSavedPosition = -1L

    /** Notes where the current episode is (cheap, no database write). */
    private fun trackEpisodePosition() {
        val id = player.currentMediaItem?.episodeId ?: return
        if (id != trackedEpisode || !trackedResolved) return
        trackedPosition = player.currentPosition
        player.duration.takeIf { it > 0 }?.let { trackedDuration = it }
    }

    /** Writes the current episode's position (in the app scope, so it outlives the service). */
    private fun saveEpisodePosition() {
        trackEpisodePosition()
        val id = trackedEpisode ?: return
        if (!trackedResolved || player.currentMediaItem?.episodeId != id) return
        val pos = trackedPosition
        val duration = trackedDuration
        if (pos == lastSavedPosition) return
        lastSavedPosition = pos
        container.appScope.launch {
            container.podcasts.saveDuration(id, (duration / 1000).toInt())
            container.podcasts.savePosition(id, pos, duration)
        }
    }

    private fun markEpisodePlayed(id: Long) {
        container.appScope.launch { container.podcasts.setPlayed(listOf(id), true) }
    }

    /**
     * A track change: an episode that played to its end is marked as listened,
     * one that was left half-way keeps its position; a new episode resumes where
     * it was left.
     */
    private fun onEpisodeTransition(item: MediaItem?, reason: Int) {
        val previous = trackedEpisode
        if (previous != null && previous != item?.episodeId) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) markEpisodePlayed(previous)
            else if (trackedResolved) {
                // Left before it even reached its saved position: what is stored stays.
                val pos = trackedPosition
                val duration = trackedDuration
                container.appScope.launch { container.podcasts.savePosition(previous, pos, duration, leaving = true) }
            }
        }
        val id = item?.episodeId
        trackedEpisode = id
        trackedPosition = 0
        trackedDuration = 0
        trackedResolved = false
        lastSavedPosition = -1L
        stallRetries = 0
        if (id == null) return
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) { trackedResolved = true; return }
        scope.launch {
            val e = container.podcasts.episodeNow(id)?.episode
            if (player.currentMediaItem?.episodeId != id || trackedEpisode != id) return@launch
            // It started from the top (a restored queue too): jump to the saved position.
            if (e != null && player.currentPosition < 1500 && !e.played && e.positionMs > 3000) {
                player.seekTo(e.positionMs)
            }
            trackedResolved = true
            trackEpisodePosition()
        }
    }

    // ------------------------------------------------------------------ stall recovery

    /** Reloads of the current item after it got stuck loading or failed. */
    private var stallRetries = 0
    private var stallJob: Job? = null

    /**
     * Podcasts (and YouTube) come from servers that sometimes stop sending data
     * half-way without closing the connection: the player then spins forever.
     * When it keeps loading for too long, reload the item from where it was.
     */
    private fun watchStall() {
        val item = player.currentMediaItem
        val stuck = player.playbackState == Player.STATE_BUFFERING && player.playWhenReady &&
            item != null && (item.isPodcast || item.isYoutube)
        if (!stuck) { stallJob?.cancel(); stallJob = null; return }
        if (stallJob?.isActive == true) return
        stallJob = scope.launch {
            delay(STALL_TIMEOUT_MS.milliseconds)
            if (player.playbackState == Player.STATE_BUFFERING && player.playWhenReady && player.currentMediaItem == item) {
                reloadCurrent()
            }
        }
    }

    /** Opens the current item again at the same position (a fresh connection). */
    private fun reloadCurrent(): Boolean {
        if (stallRetries >= MAX_STALL_RETRIES || player.mediaItemCount == 0) return false
        stallRetries++
        val position = player.currentPosition
        val play = player.playWhenReady
        exo.stop()
        exo.seekTo(position)
        exo.prepare()
        exo.playWhenReady = play
        return true
    }

    /** Notification / lock screen: seek back 10 s and forward 30 s while a podcast plays. */
    private fun updateButtons(item: MediaItem?) {
        val s = session ?: return
        if (item?.isPodcast == true) {
            val back = androidx.media3.session.CommandButton.Builder(androidx.media3.session.CommandButton.ICON_SKIP_BACK_10)
                .setPlayerCommand(Player.COMMAND_SEEK_BACK)
                .setDisplayName(getString(R.string.seek_back_10))
                .setSlots(androidx.media3.session.CommandButton.SLOT_BACK)
                .build()
            val forward = androidx.media3.session.CommandButton.Builder(androidx.media3.session.CommandButton.ICON_SKIP_FORWARD_30)
                .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
                .setDisplayName(getString(R.string.seek_forward_30))
                .setSlots(androidx.media3.session.CommandButton.SLOT_FORWARD)
                .build()
            s.setMediaButtonPreferences(listOf(back, forward))
        } else {
            s.setMediaButtonPreferences(emptyList())
        }
    }

    // ------------------------------------------------------------------ queue continuation

    private var continuing = false

    /** Queue id of the YouTube item already retried after an error (avoids retry loops). */
    private var youtubeRetried: String? = null

    /**
     * When the last song of the queue starts (and repeat is off), fetch similar
     * songs and append them so the music never stops.
     */
    private fun maybeContinueQueue() {
        if (continuing || restoring || player.reordering) return
        if (!container.settings.current.autoplay) return
        if (player.repeatMode != Player.REPEAT_MODE_OFF || player.mediaItemCount == 0) return
        if (player.hasNextMediaItem()) return
        val seed = player.currentMediaItem?.takeIf { !it.isRadio && !it.isPodcast && !it.isYoutube }?.toSong() ?: return
        continuing = true
        scope.launch {
            try {
                val exclude = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
                val more = runCatching { container.library.continuation(seed, exclude) }.getOrDefault(emptyList())
                if (more.isNotEmpty() && !player.hasNextMediaItem()) {
                    player.addMediaItems(more.map { it.toMediaItem(container.api).markedAuto() }.toMutableList())
                }
            } finally {
                continuing = false
            }
        }
    }

    // ------------------------------------------------------------------ listeners

    private inner class PlayerListener : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (icyUpdate) return
            onEpisodeTransition(mediaItem, reason)
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || mediaItem?.mediaId != scrobbleId ||
                mediaItem?.isRadio == true || mediaItem?.isPodcast == true || mediaItem?.isYoutube == true
            ) {
                onNewTrack(mediaItem)
            }
            saveQueue()
            maybeContinueQueue()
            schedulePrefetch()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (icyUpdate) return
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                maybeContinueQueue()
                schedulePrefetch()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) = maybeContinueQueue()

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            saveQueue()
            schedulePrefetch()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            if (applyingSpeed) return
            val speed = playbackParameters.speed
            // Saved for what is playing right now; a change racing a track change is left
            // to applySpeed, so a podcast speed never ends up as the music one (or back).
            val kind = kindOf(player.currentMediaItem)
            if (kind != speedKind) return
            when (kind) {
                SpeedKind.RADIO -> Unit
                SpeedKind.PODCAST -> scope.launch { container.settings.setPodcastSpeed(speed) }
                SpeedKind.MUSIC -> scope.launch { container.settings.setPlaybackSpeed(speed) }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = watchStall()

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int,
        ) {
            // A seek while paused or loading is remembered too.
            if (reason == Player.DISCONTINUITY_REASON_SEEK) trackEpisodePosition()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                if (tickJob?.isActive != true) startTicking()
                maybeAutoSleepTimer()
            } else {
                saveQueue()
                if (player.playbackState != Player.STATE_ENDED) saveEpisodePosition()
            }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val item = player.currentMediaItem ?: return
            // A podcast whose connection dropped: try again from the same spot, a few times.
            if (item.isPodcast) {
                scope.launch {
                    delay((1000L shl stallRetries.coerceAtMost(3)).milliseconds)
                    if (player.currentMediaItem == item && player.playerError != null) reloadCurrent()
                }
                return
            }
            // A YouTube audio URL can expire or be revoked mid-play: resolve it again, once.
            val video = item.mediaId.youtubeVideoId ?: return
            container.youtube.invalidate(video)
            if (youtubeRetried == item.qid) return
            youtubeRetried = item.qid
            val position = player.currentPosition
            exo.seekTo(position)
            exo.prepare()
            exo.play()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) { youtubeRetried = null; stallRetries = 0 }
            watchStall()
            // The last item of the queue played to its end.
            if (playbackState == Player.STATE_ENDED) player.currentMediaItem?.episodeId?.let(::markEpisodePlayed)
        }
    }

    private inner class SessionCallback : MediaSession.Callback {
        /**
         * Controllers may strip the stream URI when items cross the binder, so
         * resolve it again from the media id; also make sure each entry has a
         * queue id for the shuffle bookkeeping.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val api = container.api
            val resolved = mediaItems.map { item ->
                val withUri = if (item.localConfiguration != null) item
                else if (item.isRadio) item.buildUpon()
                    .setUri(item.radioStreamUrl)
                    .setCustomCacheKey(item.mediaId)
                    .build()
                else if (item.isPodcast) item.buildUpon()
                    .setUri(item.episodeAudioUrl)
                    .setCustomCacheKey(item.mediaId)
                    .build()
                else if (item.isYoutube) item.buildUpon()
                    .setUri(org.arcania.data.youtube.YouTubeRepository.watchUrl(item.mediaId.youtubeVideoId!!))
                    .setCustomCacheKey(item.mediaId)
                    .build()
                else item.buildUpon()
                    .setUri(api.streamUrl(item.mediaId))
                    .setCustomCacheKey(item.mediaId)
                    .build()
                withUri.withQid()
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }

        /** Lets "press play on the headset" resume the last queue after the app was killed. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            // Closed by the sleep timer tonight: stay quiet until the morning.
            if (closedTonight) return Futures.immediateFailedFuture(UnsupportedOperationException("closed for the night"))
            val saved = queueStore.loadBlocking()
            val items = saved?.toMediaItems().orEmpty()
            return Futures.immediateFuture(
                MediaItemsWithStartPosition(
                    items,
                    saved?.index?.coerceIn(0, (items.size - 1).coerceAtLeast(0)) ?: 0,
                    saved?.positionMs ?: 0L,
                )
            )
        }
    }
}
