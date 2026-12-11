package org.arcania.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.arcania.AppContainer
import org.arcania.container
import org.arcania.data.api.Song

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
    data class Failed(val message: String) : Loadable<Nothing>
}

/** ViewModel that loads one value from the server and can reload it. */
abstract class LoadViewModel<T>(protected val app: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow<Loadable<T>>(Loadable.Loading)
    val state: StateFlow<Loadable<T>> = _state.asStateFlow()
    private var job: Job? = null

    protected abstract suspend fun load(): T

    fun reload(silent: Boolean = false) {
        job?.cancel()
        if (!silent || _state.value !is Loadable.Ready) _state.value = Loadable.Loading
        job = viewModelScope.launch {
            _state.value = try {
                Loadable.Ready(load())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Loadable.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }
}

/** Creates a ViewModel with access to the [AppContainer]. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val app = LocalContext.current.container
    return viewModel(key = key, factory = viewModelFactory { initializer { create(app) } })
}

/** Navigation callbacks available anywhere in the tree. */
interface NavActions {
    fun openAlbum(id: String)
    fun openArtist(id: String)
    fun openPlaylist(id: String)
    fun openArtistSongs(id: String, name: String)
    fun openGenre(genre: String)
    fun openSettings()
    fun openRadio()
    fun openGame()
    fun openPodcast(id: Long)
    fun back()
}

val LocalNavActions = staticCompositionLocalOf<NavActions> { error("NavActions not provided") }

/** Opens the contextual song menu (play next, add to queue, …). */
fun interface SongMenuLauncher {
    fun open(song: Song)
}

val LocalSongMenu = staticCompositionLocalOf<SongMenuLauncher> { SongMenuLauncher { } }

fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

fun formatTotal(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return when {
        h > 0 -> "$h h $m min"
        m > 0 -> "$m min"
        else -> "${seconds.coerceAtLeast(0)} s"
    }
}

/**
 * Colour of the opaque strip behind the status bar. Screens declare the colour of
 * their top edge with [StatusBarColor]; the most recently shown one wins.
 */
class StatusBarTint {
    private val entries = androidx.compose.runtime.mutableStateListOf<Pair<Any, androidx.compose.ui.graphics.Color>>()
    val color: androidx.compose.ui.graphics.Color? get() = entries.lastOrNull()?.second

    internal fun set(owner: Any, color: androidx.compose.ui.graphics.Color) {
        val i = entries.indexOfFirst { it.first === owner }
        if (i >= 0) { if (entries[i].second != color) entries[i] = owner to color } else entries.add(owner to color)
    }

    internal fun remove(owner: Any) { entries.removeAll { it.first === owner } }
}

val LocalStatusBarTint = staticCompositionLocalOf { StatusBarTint() }

/** Paints the status bar with [color] while this composable is on screen. */
@androidx.compose.runtime.Composable
fun StatusBarColor(color: androidx.compose.ui.graphics.Color) {
    val tint = LocalStatusBarTint.current
    val owner = androidx.compose.runtime.remember { Any() }
    androidx.compose.runtime.SideEffect { tint.set(owner, color) }
    androidx.compose.runtime.DisposableEffect(tint) { onDispose { tint.remove(owner) } }
}

/**
 * Songs picked with a long press in any song list. While it is not empty, song
 * rows toggle instead of playing and a bulk-action bar replaces the bottom bar.
 */
class SongSelection {
    val songs = androidx.compose.runtime.mutableStateListOf<org.arcania.data.api.Song>()
    val active: Boolean get() = songs.isNotEmpty()

    fun isSelected(id: String) = songs.any { it.id == id }

    fun toggle(song: org.arcania.data.api.Song) {
        val i = songs.indexOfFirst { it.id == song.id }
        if (i >= 0) songs.removeAt(i) else songs.add(song)
    }

    fun clear() = songs.clear()
}

val LocalSongSelection = staticCompositionLocalOf { SongSelection() }

/** Wider than tall (a phone on its side): screens switch to side-by-side layouts. */
@Composable
fun isLandscape(): Boolean {
    val containerSize = LocalWindowInfo.current.containerSize
    return containerSize.width > containerSize.height
}

/** Share of the width taken by the scrolling side in landscape split layouts (the mini player sits over it). */
const val LANDSCAPE_LIST_FRACTION = 0.58f
