package org.arcania.ui.podcast

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Unsubscribe
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.arcania.AppContainer
import org.arcania.R
import org.arcania.container
import org.arcania.data.db.EpisodeWithPodcast
import org.arcania.data.db.PodcastEntity
import org.arcania.data.db.PodcastWithCounts
import org.arcania.data.podcast.OnlinePodcast
import org.arcania.ui.common.Loadable
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.common.appViewModel
import org.arcania.ui.components.CenteredLoading
import org.arcania.ui.components.MessageBox

// ============================================================================ view model

data class LocalResults(val podcasts: List<PodcastEntity>, val episodes: List<EpisodeWithPodcast>)

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PodcastsViewModel(private val app: AppContainer) : ViewModel() {
    private val repo = app.podcasts

    val searching = MutableStateFlow(false)
    val query = MutableStateFlow("")
    val online = MutableStateFlow(false)

    val subscriptions: StateFlow<List<PodcastWithCounts>?> = repo.subscriptions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val latest: StateFlow<List<EpisodeWithPodcast>?> = repo.latest().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val inProgress: StateFlow<List<EpisodeWithPodcast>?> = repo.inProgress().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val downloads: StateFlow<List<EpisodeWithPodcast>?> = repo.downloads().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val subscribedFeeds: StateFlow<Set<String>> = repo.subscribedFeeds.map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    /** Search inside the subscriptions (podcasts and episodes), from the local database. */
    val local: StateFlow<LocalResults?> = query.debounce(150).map { it.trim() }.distinctUntilChanged().flatMapLatest { q ->
        if (q.isEmpty()) flowOf(null)
        else combine(repo.searchPodcasts(q), repo.searchEpisodes(q)) { p, e -> LocalResults(p, e) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Online directory: search results, or the top chart while the query is empty. */
    val remote: StateFlow<Loadable<List<OnlinePodcast>>> =
        combine(query.debounce(400).map { it.trim() }.distinctUntilChanged(), online) { q, on -> q to on }
            .flatMapLatest { (q, on) ->
                if (!on) flowOf(Loadable.Ready(emptyList()))
                else kotlinx.coroutines.flow.flow {
                    emit(Loadable.Loading)
                    emit(
                        try {
                            Loadable.Ready(if (q.isEmpty()) repo.directory.top() else repo.directory.search(q))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Loadable.Failed(e.message ?: e.javaClass.simpleName)
                        }
                    )
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Loadable.Ready(emptyList()))

    /** Online result being opened (its feed is fetched before navigating). */
    val opening = MutableStateFlow<OnlinePodcast?>(null)

    fun open(p: OnlinePodcast, onOpened: (Long) -> Unit) {
        if (opening.value != null) return
        opening.value = p
        viewModelScope.launch {
            try {
                onOpened(repo.open(p))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.toast(app.context.getString(R.string.podcast_open_failed, e.message ?: e.javaClass.simpleName))
            } finally {
                opening.value = null
            }
        }
    }

    fun refreshAll() {
        app.appScope.launch {
            val failed = repo.refreshAll()
            if (failed > 0) app.toast(app.context.getString(R.string.podcast_refresh_failed, failed))
        }
    }
}

// ============================================================================ main tab

private enum class PodcastTab(val label: Int) {
    SUMMARY(R.string.podcast_tab_summary),
    NEW(R.string.podcast_tab_new),
    SUBSCRIPTIONS(R.string.podcast_tab_subscriptions),
    IN_PROGRESS(R.string.podcast_tab_in_progress),
    DOWNLOADS(R.string.podcast_tab_downloads),
}

@Composable
fun PodcastsScreen(contentPadding: PaddingValues) {
    val vm = appViewModel { PodcastsViewModel(it) }
    val searching by vm.searching.collectAsState()
    BackHandler(enabled = searching) { vm.searching.value = false; vm.query.value = "" }
    val bottom = contentPadding.calculateBottomPadding()

    AnimatedContent(searching, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "podcastSearch") { s ->
        if (s) PodcastSearch(vm, bottom) else PodcastHome(vm, bottom)
    }
}

@Composable
private fun PodcastHome(vm: PodcastsViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val app = LocalContext.current.container
    val refreshing by app.podcasts.refreshing.collectAsState()
    var tab by rememberSaveable { mutableStateOf(PodcastTab.SUMMARY) }
    var addUrl by remember { mutableStateOf(false) }
    val nav = LocalNavActions.current

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.podcasts), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (refreshing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else IconButton(onClick = vm::refreshAll) { Icon(Icons.Rounded.Refresh, stringResource(R.string.podcast_refresh)) }
            }
            IconButton(onClick = { addUrl = true }) { Icon(Icons.Rounded.RssFeed, stringResource(R.string.podcast_add_url)) }
            IconButton(onClick = { vm.searching.value = true }) { Icon(Icons.Rounded.Search, stringResource(R.string.nav_search)) }
        }
        PrimaryScrollableTabRow(
            selectedTabIndex = tab.ordinal,
            edgePadding = 16.dp,
            containerColor = Color.Transparent,
            divider = {},
        ) {
            PodcastTab.entries.forEach { t ->
                Tab(selected = tab == t, onClick = { tab = t }, text = { Text(stringResource(t.label)) })
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                PodcastTab.SUMMARY -> PodcastSummary(vm, bottom, onMore = { tab = it }, onOpen = { nav.openPodcast(it) })
                PodcastTab.NEW -> EpisodeList(vm.latest.collectAsState().value, bottom, R.string.podcast_no_subscriptions, showPodcast = true)
                PodcastTab.SUBSCRIPTIONS -> SubscriptionGrid(vm.subscriptions.collectAsState().value, bottom) { nav.openPodcast(it) }
                PodcastTab.IN_PROGRESS -> EpisodeList(vm.inProgress.collectAsState().value, bottom, R.string.podcast_no_in_progress, showPodcast = true)
                PodcastTab.DOWNLOADS -> EpisodeList(vm.downloads.collectAsState().value, bottom, R.string.podcast_no_downloads, showPodcast = true)
            }
        }
    }
    if (addUrl) AddFeedDialog(onDismiss = { addUrl = false }) { id -> addUrl = false; nav.openPodcast(id) }
}

@Composable
private fun EpisodeList(list: List<EpisodeWithPodcast>?, bottom: androidx.compose.ui.unit.Dp, empty: Int, showPodcast: Boolean) {
    val player = LocalContext.current.container.player
    val source = stringResource(R.string.podcasts)
    if (list == null) { CenteredLoading(); return }
    if (list.isEmpty()) { MessageBox(text = stringResource(empty), icon = Icons.Rounded.Podcasts); return }
    LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
        items(list, key = { it.episode.id }) { item ->
            EpisodeRow(item, showPodcast = showPodcast, onPlay = { player.playEpisodes(listOf(item), source = item.podcastTitle.ifEmpty { source }) })
        }
    }
}

@Composable
private fun SubscriptionGrid(list: List<PodcastWithCounts>?, bottom: androidx.compose.ui.unit.Dp, onOpen: (Long) -> Unit) {
    if (list == null) { CenteredLoading(); return }
    if (list.isEmpty()) { MessageBox(text = stringResource(R.string.podcast_no_subscriptions), icon = Icons.Rounded.Podcasts); return }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(list, key = { it.podcast.id }) { p -> SubscriptionCard(p, Modifier.fillMaxWidth()) { onOpen(p.podcast.id) } }
    }
}

@Composable
private fun SubscriptionCard(p: PodcastWithCounts, modifier: Modifier, onOpen: () -> Unit) {
    Column(modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onOpen)) {
        Box {
            org.arcania.ui.components.CoverArt(
                null, Modifier.fillMaxWidth().aspectRatio(1f), url = p.podcast.imageUrl,
                shape = MaterialTheme.shapes.medium, placeholder = Icons.Rounded.Podcasts,
            )
            if (p.unplayed > 0) {
                Text(
                    if (p.unplayed > 99) "99+" else "${p.unplayed}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            p.podcast.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
    }
}

// ============================================================================ summary

private const val SUMMARY_ITEMS = 10

/** First tab: a row of each list (in progress, new, subscriptions, downloads), each leading to its own tab. */
@Composable
private fun PodcastSummary(
    vm: PodcastsViewModel,
    bottom: androidx.compose.ui.unit.Dp,
    onMore: (PodcastTab) -> Unit,
    onOpen: (Long) -> Unit,
) {
    val player = LocalContext.current.container.player
    val inProgress by vm.inProgress.collectAsState()
    val latest by vm.latest.collectAsState()
    val subscriptions by vm.subscriptions.collectAsState()
    val downloads by vm.downloads.collectAsState()
    if (inProgress == null || latest == null || subscriptions == null || downloads == null) { CenteredLoading(); return }
    if (subscriptions!!.isEmpty() && downloads!!.isEmpty() && inProgress!!.isEmpty()) {
        MessageBox(text = stringResource(R.string.podcast_no_subscriptions), icon = Icons.Rounded.Podcasts)
        return
    }
    val source = stringResource(R.string.podcasts)

    @Composable
    fun EpisodesRow(title: Int, tab: PodcastTab, list: List<EpisodeWithPodcast>) {
        if (list.isEmpty()) return
        SummaryHeader(stringResource(title)) { onMore(tab) }
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(list.take(SUMMARY_ITEMS), key = { it.episode.id }) { item ->
                EpisodeCard(item, onPlay = { player.playEpisodes(listOf(item), source = item.podcastTitle.ifEmpty { source }) })
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottom + 16.dp)) {
        EpisodesRow(R.string.podcast_tab_in_progress, PodcastTab.IN_PROGRESS, inProgress!!)
        EpisodesRow(R.string.podcast_tab_new, PodcastTab.NEW, latest!!)
        if (subscriptions!!.isNotEmpty()) {
            SummaryHeader(stringResource(R.string.podcast_tab_subscriptions)) { onMore(PodcastTab.SUBSCRIPTIONS) }
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(subscriptions!!.take(SUMMARY_ITEMS), key = { it.podcast.id }) { p ->
                    SubscriptionCard(p, Modifier.width(120.dp)) { onOpen(p.podcast.id) }
                }
            }
        }
        EpisodesRow(R.string.podcast_tab_downloads, PodcastTab.DOWNLOADS, downloads!!)
    }
}

/** Group title with its "Show more" link on the same line. */
@Composable
private fun SummaryHeader(title: String, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        androidx.compose.material3.TextButton(onClick = onMore) { Text(stringResource(R.string.show_more)) }
    }
}

// ============================================================================ search

@Composable
private fun PodcastSearch(vm: PodcastsViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val query by vm.query.collectAsState()
    val online by vm.online.collectAsState()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val nav = LocalNavActions.current
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.searching.value = false; vm.query.value = "" }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            TextField(
                value = query,
                onValueChange = { vm.query.value = it },
                placeholder = {
                    Text(
                        stringResource(if (online) R.string.podcast_search_online_hint else R.string.podcast_search_hint),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = { Icon(if (online) Icons.Rounded.Language else Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Rounded.Close, null) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                shape = MaterialTheme.shapes.extraLarge,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        // Subscriptions or the online directory.
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { vm.online.value = !online }
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Language, null, tint = if (online) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.podcast_search_online), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(online, { vm.online.value = it })
        }

        Box(Modifier.weight(1f)) {
            if (online) OnlineResults(vm, query, bottom)
            else LocalSearchResults(vm, query, bottom) { nav.openPodcast(it) }
        }
    }
}

@Composable
private fun LocalSearchResults(vm: PodcastsViewModel, query: String, bottom: androidx.compose.ui.unit.Dp, onOpen: (Long) -> Unit) {
    val result by vm.local.collectAsState()
    val player = LocalContext.current.container.player
    val r = result
    when {
        query.isBlank() -> MessageBox(text = stringResource(R.string.podcast_search_empty), icon = Icons.Rounded.Search)
        r == null -> Unit
        r.podcasts.isEmpty() && r.episodes.isEmpty() -> MessageBox(text = stringResource(R.string.no_results), icon = Icons.Rounded.SearchOff) {
            FilledTonalButton(onClick = { vm.online.value = true }) { Text(stringResource(R.string.podcast_search_online_hint)) }
        }
        else -> LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
            items(r.podcasts, key = { "p" + it.id }) { p ->
                PodcastListRow(p.title, p.author, p.imageUrl, subscribed = true, busy = false) { onOpen(p.id) }
            }
            items(r.episodes, key = { "e" + it.episode.id }) { item ->
                EpisodeRow(item, showPodcast = true, onPlay = { player.playEpisodes(listOf(item), source = item.podcastTitle) })
            }
        }
    }
}

@Composable
private fun OnlineResults(vm: PodcastsViewModel, query: String, bottom: androidx.compose.ui.unit.Dp) {
    val state by vm.remote.collectAsState()
    val subscribed by vm.subscribedFeeds.collectAsState()
    val opening by vm.opening.collectAsState()
    val nav = LocalNavActions.current
    when (val s = state) {
        Loadable.Loading -> CenteredLoading()
        is Loadable.Failed -> MessageBox(text = stringResource(R.string.error_generic) + "\n" + s.message, icon = Icons.Rounded.SearchOff)
        is Loadable.Ready -> {
            if (s.value.isEmpty()) {
                if (query.isNotBlank()) MessageBox(text = stringResource(R.string.no_results), icon = Icons.Rounded.SearchOff)
                return
            }
            LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
                if (query.isBlank()) item {
                    Text(
                        stringResource(R.string.podcast_top), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(s.value, key = { (it.itunesId ?: it.feedUrl.hashCode()).toString() + it.title }) { p ->
                    PodcastListRow(
                        p.title,
                        listOfNotNull(p.author, p.genre).joinToString(" · "),
                        p.imageUrl,
                        subscribed = p.feedUrl != null && p.feedUrl in subscribed,
                        busy = opening == p,
                    ) { vm.open(p) { id -> nav.openPodcast(id) } }
                }
            }
        }
    }
}

@Composable
private fun PodcastListRow(title: String, subtitle: String?, imageUrl: String?, subscribed: Boolean, busy: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PodcastArt(imageUrl, 56.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(
                subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            when {
                busy -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                subscribed -> Icon(Icons.Rounded.CheckCircle, stringResource(R.string.podcast_subscribed), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun AddFeedDialog(onDismiss: () -> Unit, onAdded: (Long) -> Unit) {
    val app = LocalContext.current.container
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val valid = url.trim().let { it.startsWith("http://", true) || it.startsWith("https://", true) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Rounded.RssFeed, null) },
        title = { Text(stringResource(R.string.podcast_add_url)) },
        text = {
            Column {
                OutlinedTextField(
                    url, { url = it; error = null }, singleLine = true,
                    label = { Text(stringResource(R.string.podcast_feed_url)) },
                    placeholder = { Text("https://…") },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    enabled = !busy,
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid && !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val id = app.podcasts.subscribeUrl(url)
                            onAdded(id)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: e.javaClass.simpleName
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(R.string.podcast_subscribe)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}

// ============================================================================ podcast detail

@Composable
fun PodcastScreen(id: Long, contentPadding: PaddingValues) {
    val context = LocalContext.current
    val app = context.container
    val nav = LocalNavActions.current
    val podcast by remember(id) { app.podcasts.podcast(id) }.collectAsState(null)
    val episodes by remember(id) { app.podcasts.episodesOf(id) }.collectAsState(null)
    var hidePlayed by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmUnsubscribe by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            runCatching { app.podcasts.refresh(id) }
                .onFailure { e -> if (e !is CancellationException) app.toast(app.context.getString(R.string.podcast_open_failed, e.message ?: "")) }
            refreshing = false
        }
    }

    val p = podcast
    // Unsubscribed (deleted): leave the screen.
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(p) { if (p != null) seen = true else if (seen) nav.back() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (refreshing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else IconButton(onClick = ::refresh) { Icon(Icons.Rounded.Refresh, stringResource(R.string.podcast_refresh)) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, null) }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.podcast_mark_all_played)) },
                        leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) },
                        onClick = { menu = false; app.appScope.launch { app.podcasts.markAllPlayed(id) } },
                    )
                    if (!p?.link.isNullOrBlank()) DropdownMenuItem(
                        text = { Text(stringResource(R.string.podcast_open_website)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = {
                            menu = false
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, p.link.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        },
                    )
                    if (p?.subscribed == true) DropdownMenuItem(
                        text = { Text(stringResource(R.string.podcast_unsubscribe)) },
                        leadingIcon = { Icon(Icons.Rounded.Unsubscribe, null) },
                        onClick = { menu = false; confirmUnsubscribe = true },
                    )
                }
            }
        }
        if (p == null) { CenteredLoading(); return@Column }

        val list = episodes
        val shown = list?.let { if (hidePlayed) it.filter { e -> !e.episode.played } else it }
        LazyColumn(contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
            item {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    PodcastArt(p.imageUrl, 120.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        p.author?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        list?.let {
                            Text(
                                stringResource(R.string.podcast_n_episodes, it.size),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (p.subscribed) {
                        OutlinedButton(onClick = { confirmUnsubscribe = true }) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.podcast_subscribed))
                        }
                    } else {
                        Button(onClick = {
                            app.appScope.launch {
                                app.podcasts.setSubscribed(id, true)
                                app.toast(app.context.getString(R.string.podcast_subscribed_toast, p.title))
                            }
                        }) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.podcast_subscribe))
                        }
                    }
                    // Resume the latest unfinished episode.
                    val next = list?.firstOrNull { !it.episode.played }
                    if (next != null) {
                        FilledTonalButton(onClick = { app.player.playEpisodes(listOf(next), source = p.title) }) {
                            Icon(if (next.episode.positionMs > 0) Icons.Rounded.History else Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.podcast_play_all))
                        }
                    }
                }
            }
            if (!p.description.isNullOrBlank()) item {
                Text(
                    htmlToPlain(p.description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    FilterChip(
                        selected = hidePlayed,
                        onClick = { hidePlayed = !hidePlayed },
                        label = { Text(stringResource(R.string.podcast_hide_played)) },
                        leadingIcon = if (hidePlayed) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null,
                    )
                }
            }
            when {
                shown == null -> item { Box(Modifier.fillMaxWidth().height(160.dp)) { CenteredLoading() } }
                shown.isEmpty() -> item { MessageBox(
                    modifier = Modifier.height(240.dp),
                    text = stringResource(R.string.podcast_no_episodes),
                    icon = Icons.Rounded.Podcasts, )
                }
                else -> items(shown, key = { it.episode.id }) { item ->
                    EpisodeRow(item, showPodcast = false, onPlay = { app.player.playEpisodes(listOf(item), source = p.title) })
                }
            }
        }
    }

    if (confirmUnsubscribe && p != null) {
        AlertDialog(
            onDismissRequest = { confirmUnsubscribe = false },
            title = { Text(stringResource(R.string.podcast_unsubscribe)) },
            text = { Text(stringResource(R.string.podcast_unsubscribe_confirm, p.title)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnsubscribe = false
                    app.appScope.launch { app.podcasts.setSubscribed(id, false) }
                }) { Text(stringResource(R.string.podcast_unsubscribe), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmUnsubscribe = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
