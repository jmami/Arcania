package org.sinfonier.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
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
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.data.AccentMode
import org.sinfonier.data.ThemeMode
import org.sinfonier.ui.common.LocalNavActions
import org.sinfonier.ui.common.NavActions
import org.sinfonier.ui.components.SongMenuHost
import org.sinfonier.ui.components.rememberArtworkColor
import org.sinfonier.ui.detail.AlbumScreen
import org.sinfonier.ui.detail.ArtistScreen
import org.sinfonier.ui.detail.PlaylistScreen
import org.sinfonier.ui.detail.PlaylistsScreen
import org.sinfonier.ui.home.HomeScreen
import org.sinfonier.ui.library.LibraryScreen
import org.sinfonier.ui.login.LoginScreen
import org.sinfonier.ui.player.MiniPlayer
import org.sinfonier.ui.player.PlayerScreen
import org.sinfonier.ui.search.SearchScreen
import org.sinfonier.ui.settings.SettingsScreen
import org.sinfonier.ui.theme.SinfonierTheme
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

private data class TopLevel(val route: Any, val type: KClass<*>, val icon: ImageVector, val label: Int)

private val topLevel = listOf(
    TopLevel(HomeRoute, HomeRoute::class, Icons.Rounded.Home, R.string.nav_home),
    TopLevel(LibraryRoute, LibraryRoute::class, Icons.Rounded.LibraryMusic, R.string.nav_library),
    TopLevel(PlaylistsRoute, PlaylistsRoute::class, Icons.AutoMirrored.Rounded.QueueMusic, R.string.nav_playlists),
    TopLevel(SearchRoute, SearchRoute::class, Icons.Rounded.Search, R.string.nav_search),
)

class MainActivity : ComponentActivity() {

    private val openPlayerRequests = MutableStateFlow(0)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(org.sinfonier.ui.common.AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) openPlayerRequests.value++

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
                AccentMode.ARTWORK -> artworkColor
                AccentMode.SYSTEM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (dark) androidx.compose.material3.dynamicDarkColorScheme(context).primary
                    else androidx.compose.material3.dynamicLightColorScheme(context).primary
                } else null
                AccentMode.CUSTOM -> Color(settings.accentColor)
            }
            SinfonierTheme(dark = dark, accent = accent, pureBlack = settings.pureBlack) {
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

    val statusTint = remember { org.sinfonier.ui.common.StatusBarTint() }
    CompositionLocalProvider(LocalNavActions provides actions, org.sinfonier.ui.common.LocalStatusBarTint provides statusTint) {
        SongMenuHost(onNavigate = { expanded = false }) {
            Box(Modifier.fillMaxSize()) {
                Scaffold(
                    contentWindowInsets = WindowInsets(0),
                    snackbarHost = { SnackbarHost(snackbar) },
                    bottomBar = {
                        Column {
                            val filter by app.library.filter.collectAsState()
                            AnimatedVisibility(filter.offline) { OfflineBanner() }
                            AnimatedVisibility(
                                visible = playerState.hasMedia,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut(),
                            ) {
                                MiniPlayer(playerState, onExpand = { expanded = true }, modifier = Modifier.padding(bottom = 6.dp))
                            }
                            BottomBar(nav)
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
                        composable<RadioRoute> { org.sinfonier.ui.library.RadioScreen(content) }
                        composable<AlbumRoute> { AlbumScreen(it.toRoute<AlbumRoute>().id, content) }
                        composable<ArtistRoute> { ArtistScreen(it.toRoute<ArtistRoute>().id, content) }
                        composable<PlaylistRoute> { PlaylistScreen(it.toRoute<PlaylistRoute>().id, content) }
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
        androidx.compose.foundation.layout.Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CloudOff, null, Modifier.padding(end = 10.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.offline_banner), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController) {
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        topLevel.forEach { item ->
            val selected = destination?.hierarchy?.any { it.hasRoute(item.type) } == true
            NavigationBarItem(
                selected = selected,
                onClick = {
                    nav.navigate(item.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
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
    override fun openSettings() = nav.navigate(SettingsRoute) { launchSingleTop = true }
    override fun openRadio() = nav.navigate(RadioRoute) { launchSingleTop = true }
    override fun back() { nav.popBackStack() }
}

