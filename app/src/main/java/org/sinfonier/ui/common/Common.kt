package org.sinfonier.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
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
import org.sinfonier.AppContainer
import org.sinfonier.container
import org.sinfonier.data.api.Song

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
    fun openSettings()
    fun openRadio()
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
