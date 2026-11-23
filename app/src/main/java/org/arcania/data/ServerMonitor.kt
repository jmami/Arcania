package org.arcania.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.arcania.data.api.SubsonicClient
import kotlin.time.Duration.Companion.milliseconds

/**
 * Knows whether the Navidrome server answers. Playback and API failures mark it
 * unreachable; while it is, a probe pings it periodically and clears the flag
 * as soon as it answers again. [retry] probes right away (the banner's button).
 */
class ServerMonitor(
    private val api: SubsonicClient,
    private val settings: SettingsRepository,
    private val network: NetworkMonitor,
    private val scope: CoroutineScope,
) {
    @Volatile private var pinging = false

    init {
        api.reachability = { ok -> if (ok) markUp() else if (!pinging) suspect() }
    }

    private val _reachable = MutableStateFlow(true)
    val reachable: StateFlow<Boolean> = _reachable.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private var probe: Job? = null
    /** Called when the server answers again (e.g. to resume playback). */
    var onBack: (() -> Unit)? = null
    /** Called when the server is found to be down. */
    var onDown: (() -> Unit)? = null

    /** Pings the server (bounded by a short timeout). */
    suspend fun ping(): Boolean {
        val creds = settings.current.credentials ?: return true
        pinging = true
        try {
            return withTimeoutOrNull(10_000.milliseconds) { runCatching { api.ping(creds) }.isSuccess } ?: false
        } finally {
            pinging = false
        }
    }

    /** Something failed: confirm with a ping and, if the server is down, report it. */
    fun suspect() {
        if (!_reachable.value) return
        scope.launch { if (!ping()) markDown() }
    }

    fun markDown() {
        // Without a network the offline banner already explains it.
        if (!_reachable.value || !network.online.value) return
        _reachable.value = false
        onDown?.invoke()
        probe?.cancel()
        probe = scope.launch {
            while (isActive && !_reachable.value) {
                delay(15_000.milliseconds)
                if (ping()) markUp()
            }
        }
    }

    fun markUp() {
        if (_reachable.value) return
        _reachable.value = true
        probe?.cancel()
        onBack?.invoke()
    }

    /** Manual retry from the UI. */
    fun retry() {
        if (_checking.value) return
        scope.launch {
            _checking.value = true
            val ok = ping()
            _checking.value = false
            if (ok) markUp() else markDown()
        }
    }
}
