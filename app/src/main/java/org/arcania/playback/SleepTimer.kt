package org.arcania.playback

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime

/**
 * Sleep timer: pauses playback when it runs out. Like AntennaPod's, it only
 * counts down while something is playing; the playback service drives it
 * (see [PlaybackService]) and fades the volume out over the last seconds.
 */
class SleepTimer {
    private val _remaining = MutableStateFlow<Long?>(null)

    /** Milliseconds left, or null when the timer is off. */
    val remaining: StateFlow<Long?> = _remaining.asStateFlow()

    private val _closeRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The timer closed the app for the night: open screens finish themselves. */
    val closeRequests: SharedFlow<Unit> = _closeRequests

    internal fun requestClose() { _closeRequests.tryEmit(Unit) }

    /** Set when the user turns off an automatic timer: no new one until the night is over. */
    private var autoSuppressed = false

    fun start(minutes: Int) { _remaining.value = minutes * 60_000L }

    fun extend(minutes: Int) { _remaining.value = (_remaining.value ?: 0L) + minutes * 60_000L }

    fun cancel() {
        if (_remaining.value != null && isNight()) autoSuppressed = true
        _remaining.value = null
    }

    /** Counts [elapsedMs] of playback; returns what is left (0 means time is up). */
    internal fun consume(elapsedMs: Long): Long? {
        val left = _remaining.value ?: return null
        val now = (left - elapsedMs).coerceAtLeast(0)
        _remaining.value = now
        return now
    }

    internal fun finished() { _remaining.value = null }

    /** Starts [minutes] if the timer is off, it is night and the user didn't turn it off tonight. */
    internal fun maybeAutoStart(minutes: Int): Boolean {
        if (!isNight()) { autoSuppressed = false; return false }
        if (_remaining.value != null || autoSuppressed) return false
        start(minutes)
        return true
    }

    companion object {
        const val FADE_MS = 10_000L
        const val NIGHT_FROM = 22
        const val NIGHT_TO = 8

        fun isNight(time: LocalTime = LocalTime.now()) = time.hour >= NIGHT_FROM || time.hour < NIGHT_TO

        /** The app was closed by the timer during this same night (so nothing may restart playback by itself). */
        fun closedTonight(closedAt: Long, now: Long = System.currentTimeMillis()) =
            closedAt > 0 && now - closedAt in 0..12 * 3600_000L && isNight()
    }
}
