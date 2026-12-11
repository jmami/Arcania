package org.arcania.ui

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.navigation.NavDestination.Companion.hasRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import org.arcania.R
import org.arcania.container
import org.arcania.data.AccentMode
import org.arcania.data.ThemeMode
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.common.NavActions
import org.arcania.ui.components.SongMenuHost
import org.arcania.ui.components.rememberArtworkColor
import org.arcania.ui.detail.AlbumScreen
import org.arcania.ui.detail.ArtistScreen
import org.arcania.ui.detail.PlaylistScreen
import org.arcania.ui.detail.PlaylistsScreen
import org.arcania.ui.home.HomeScreen
import org.arcania.ui.library.LibraryScreen
import org.arcania.ui.login.LoginScreen
import org.arcania.ui.player.MiniPlayer
import org.arcania.ui.player.PlayerScreen
import org.arcania.ui.search.SearchScreen
import org.arcania.ui.settings.SettingsScreen
import org.arcania.ui.theme.ArcaniaTheme
import kotlin.reflect.KClass

@Serializable data object HomeRoute
@Serializable data object LibraryRoute
@Serializable data object PlaylistsRoute
@Serializable data object SearchRoute
@Serializable data object SettingsRoute
@Serializable data object RadioRoute
@Serializable data class AlbumRoute(val id: String)
@Serializable data class ArtistRoute(val id: String)
@Serializable data class PlaylistRoute(val id: String)
@Serializable data class ArtistSongsRoute(val id: String, val name: String)
@Serializable data class GenreRoute(val genre: String)
@Serializable data object PodcastsRoute
@Serializable data class PodcastRoute(val id: Long)
@Serializable data object GameRoute

private data class TopLevel(val route: Any, val type: KClass<*>, val icon: ImageVector, val label: Int)

private val topLevel = listOf(
    TopLevel(HomeRoute, HomeRoute::class, Icons.Rounded.Home, R.string.nav_home),
    TopLevel(LibraryRoute, LibraryRoute::class, Icons.Rounded.LibraryMusic, R.string.nav_library),
    TopLevel(PlaylistsRoute, PlaylistsRoute::class, Icons.AutoMirrored.Rounded.QueueMusic, R.string.nav_playlists),
    TopLevel(PodcastsRoute, PodcastsRoute::class, Icons.Rounded.Podcasts, R.string.nav_podcasts),
    TopLevel(SearchRoute, SearchRoute::class, Icons.Rounded.Search, R.string.nav_search),
)

class MainActivity : ComponentActivity() {

    private val openPlayerRequests = MutableStateFlow(0)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(org.arcania.ui.common.AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) openPlayerRequests.value++
        // The sleep timer closed the app for the night.
        lifecycleScope.launch { container.sleepTimer.closeRequests.collect { finishAndRemoveTask() } }

        setContent {
            val app = container
            val settings by app.settings.settings.collectAsState()
            val dark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            val playerState by app.player.state.collectAsState()
            val artworkColor = rememberArtworkColor(playerState.current?.mediaMetadata?.artworkUri?.toString())

            val context = androidx.compose.ui.platform.LocalContext.current
            val accent = when (settings.accentMode) {
                AccentMode.PALETTE -> null
                AccentMode.ARTWORK -> artworkColor
                AccentMode.SYSTEM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (dark) androidx.compose.material3.dynamicDarkColorScheme(context).primary
                    else androidx.compose.material3.dynamicLightColorScheme(context).primary
                } else null
                AccentMode.CUSTOM -> Color(settings.accentColor)
            }
            ArcaniaTheme(dark = dark, accent = accent, pureBlack = settings.pureBlack, palette = settings.palette) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    if (settings.credentials == null) LoginScreen()
                    else MainContent(openPlayerRequests.collectAsState().value)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) openPlayerRequests.value++
    }

    override fun onStart() {
        super.onStart()
        if (container.settings.current.credentials != null) container.player.connect()
    }

    override fun onStop() {
        super.onStop()
        container.player.disconnect()
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "open_player"
    }
}

@Composable
private fun MainContent(openPlayerRequest: Int) {
    val app = androidx.compose.ui.platform.LocalContext.current.container
    val nav = rememberNavController()
    val playerState by app.player.state.collectAsState()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { app.player.connect() }
    LaunchedEffect(openPlayerRequest) { if (openPlayerRequest > 0) expanded = true }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(expanded) {
        if (expanded) { focusManager.clearFocus(force = true); keyboard?.hide() }
    }
    LaunchedEffect(Unit) { app.messages.collect { snackbar.showSnackbar(it) } }
    NotificationPermission()

    val actions = remember(nav) { NavActionsImpl(nav) }

    val statusTint = remember { org.arcania.ui.common.StatusBarTint() }
    val selection = remember { org.arcania.ui.common.SongSelection() }
    // A selection belongs to the list it was made in: drop it on navigation.
    val backEntry by nav.currentBackStackEntryAsState()
    LaunchedEffect(backEntry?.id, expanded) { selection.clear() }
    // The quiz takes the whole screen: no tabs or mini player under it.
    val inGame = backEntry?.destination?.hasRoute(GameRoute::class) == true
    androidx.activity.compose.BackHandler(enabled = selection.active && !expanded) { selection.clear() }
    CompositionLocalProvider(
        LocalNavActions provides actions,
        org.arcania.ui.common.LocalStatusBarTint provides statusTint,
        org.arcania.ui.common.LocalSongSelection provides selection,
    ) {
        SongMenuHost(onNavigate = { expanded = false }) {
            Box(Modifier.fillMaxSize()) {
              val landscape = org.arcania.ui.common.isLandscape()
              // Landscape: the tabs move to a rail on the left so the content keeps its height.
              Row(Modifier.fillMaxSize()) {
                if (landscape && !inGame) SideRail(nav)
                Scaffold(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (landscape) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                            else Modifier
                        ),
                    contentWindowInsets = WindowInsets(0),
                    snackbarHost = { SnackbarHost(snackbar) },
                    bottomBar = {
                      // Landscape: only over the right-hand (scrolling) side, so the fixed
                      // left pane of albums, artists and playlists stays uncovered.
                      Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.BottomEnd) {
                        Column(
                            // Without the bottom bar, keep the mini player off the gesture handle.
                            if (landscape) Modifier
                                .fillMaxWidth(org.arcania.ui.common.LANDSCAPE_LIST_FRACTION)
                                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                            else Modifier
                        ) {
                            val filter by app.library.filter.collectAsState()
                            AnimatedVisibility(filter.offline) { OfflineBanner() }
                            val serverUp by app.server.reachable.collectAsState()
                            AnimatedVisibility(!serverUp && !filter.offline) {
                                org.arcania.ui.components.ServerDownBanner(Modifier.padding(horizontal = 8.dp).padding(bottom = 6.dp))
                            }
                            if (selection.active) {
                                org.arcania.ui.components.SelectionActionBar(selection)
                            } else if (!inGame) {
                                AnimatedVisibility(
                                    visible = playerState.hasMedia,
                                    enter = slideInVertically { it } + fadeIn(),
                                    exit = slideOutVertically { it } + fadeOut(),
                                ) {
                                    MiniPlayer(playerState, onExpand = { expanded = true }, modifier = Modifier.padding(bottom = 6.dp))
                                }
                                if (!landscape) BottomBar(nav)
                            }
                        }
                      }
                    },
                ) { padding ->
                    val content = PaddingValues(bottom = padding.calculateBottomPadding())
                    NavHost(nav, startDestination = HomeRoute, modifier = Modifier.fillMaxSize()) {
                        composable<HomeRoute> { HomeScreen(content) }
                        composable<LibraryRoute> { LibraryScreen(content) }
                        composable<PlaylistsRoute> { PlaylistsScreen(content) }
                        composable<SearchRoute> { SearchScreen(content) }
                        composable<SettingsRoute> { SettingsScreen(content) }
                        composable<RadioRoute> { org.arcania.ui.library.RadioScreen(content) }
                        composable<AlbumRoute> { AlbumScreen(it.toRoute<AlbumRoute>().id, content) }
                        composable<ArtistRoute> { ArtistScreen(it.toRoute<ArtistRoute>().id, content) }
                        composable<PlaylistRoute> { PlaylistScreen(it.toRoute<PlaylistRoute>().id, content) }
                        composable<ArtistSongsRoute> {
                            val r = it.toRoute<ArtistSongsRoute>()
                            org.arcania.ui.detail.ArtistSongsScreen(r.id, r.name, content)
                        }
                        composable<GenreRoute> { org.arcania.ui.detail.GenreSongsScreen(it.toRoute<GenreRoute>().genre, content) }
                        composable<PodcastsRoute> { org.arcania.ui.podcast.PodcastsScreen(content) }
                        composable<GameRoute> { org.arcania.game.GameScreen(content) }
                        composable<PodcastRoute> { org.arcania.ui.podcast.PodcastScreen(it.toRoute<PodcastRoute>().id, content) }
                    }
                }
              }

                // Solid status bar in the colour of the screen's top edge, so
                // scrolled content never shows through the clock and icons.
                val barColor by androidx.compose.animation.animateColorAsState(
                    statusTint.color ?: MaterialTheme.colorScheme.background, label = "statusBar",
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(barColor)
                )

                AnimatedVisibility(
                    visible = selection.active,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                ) { org.arcania.ui.components.SelectionTopBar(selection) }

                AnimatedVisibility(
                    visible = expanded && playerState.hasMedia,
                    enter = slideInVertically(tween(380)) { it },
                    exit = slideOutVertically(tween(320)) { it },
                ) {
                    PlayerScreen(playerState, onCollapse = { expanded = false })
                }
            }
        }
    }
}

@Composable
private fun OfflineBanner() {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 6.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CloudOff, null, Modifier.padding(end = 10.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.offline_banner), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Inner screens (album, artist, settings…) belong to the tab they were opened
 * from: the closest top-level destination below them in the back stack.
 */
@Composable
private fun currentTab(nav: NavHostController): TopLevel? {
    val currentEntry by nav.currentBackStackEntryAsState()
    val entry = currentEntry ?: return null
    return remember(entry) {
        topLevel.lastOrNull { item ->
            runCatching { nav.getBackStackEntry(item.route) }.isSuccess
        }
    }
}

private fun NavHostController.openTab(item: TopLevel, selected: Boolean) {
    if (selected) {
        // Tapping the current tab again goes back to its first screen.
        popBackStack(item.route, inclusive = false)
    } else navigate(item.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Landscape replacement for [BottomBar]: the same tabs, stacked on the left edge. */
/** The tabs shown: Podcasts can be hidden in the settings. */
@Composable
private fun visibleTabs(): List<TopLevel> {
    val show = androidx.compose.ui.platform.LocalContext.current.container.settings.settings.collectAsState().value.showPodcasts
    return remember(show) { if (show) topLevel else topLevel.filter { it.route != PodcastsRoute } }
}

@Composable
private fun SideRail(nav: NavHostController) {
    val owner = currentTab(nav)
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        windowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
    ) {
        Spacer(Modifier.weight(1f))
        visibleTabs().forEach { item ->
            val selected = owner == item
            NavigationRailItem(
                selected = selected,
                onClick = { nav.openTab(item, selected) },
                icon = { Icon(item.icon, null) },
                label = { Text(stringResource(item.label)) },
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun BottomBar(nav: NavHostController) {
    val owner = currentTab(nav)
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        visibleTabs().forEach { item ->
            val selected = owner == item
            NavigationBarItem(
                selected = selected,
                onClick = { nav.openTab(item, selected) },
                icon = { Icon(item.icon, null) },
                label = { Text(stringResource(item.label)) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun NotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private class NavActionsImpl(private val nav: NavHostController) : NavActions {
    override fun openAlbum(id: String) = nav.navigate(AlbumRoute(id))
    override fun openArtist(id: String) = nav.navigate(ArtistRoute(id))
    override fun openPlaylist(id: String) = nav.navigate(PlaylistRoute(id))
    override fun openArtistSongs(id: String, name: String) = nav.navigate(ArtistSongsRoute(id, name))
    override fun openGenre(genre: String) = nav.navigate(GenreRoute(genre))
    override fun openSettings() = nav.navigate(SettingsRoute) { launchSingleTop = true }
    override fun openRadio() = nav.navigate(RadioRoute) { launchSingleTop = true }
    override fun openGame() = nav.navigate(GameRoute) { launchSingleTop = true }
    override fun openPodcast(id: Long) = nav.navigate(PodcastRoute(id))
    override fun back() { nav.popBackStack() }
}

