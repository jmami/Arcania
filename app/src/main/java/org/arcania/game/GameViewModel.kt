package org.arcania.game

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import org.arcania.AppContainer
import org.arcania.R
import org.arcania.data.api.Song
import org.arcania.data.db.GenreCount
import org.arcania.data.db.YearBucket
import org.arcania.data.db.toSong
import java.util.Calendar
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** What the question screen shows while a song is playing. */
data class QuestionUi(
    val loading: Boolean = true,
    val elapsedMs: Long = 0,
    /** Total time of the question (the slow-motion ramp + tail, the cover steps...); snippets use listen/answer below. */
    val windowMs: Long = 1,
    val multiplier: Float = 1f,
    /** Snippet: the music is still playing. */
    val snippetPlaying: Boolean = false,
    /** Snippet: how far into the piece the music has got, over every listen. */
    val heardMs: Long = 0,
    val extensions: Int = 0,
    val speed: Float = 1f,
    /** Someone called the answer: the clock is stopped. */
    val called: Boolean = false,
    val yearChoices: List<Int> = emptyList(),
    val yearGuesses: Map<Int, Int> = emptyMap(),
    /** Lyrics rounds: every verse on offer, and how many are on screen. */
    val lyrics: List<String> = emptyList(),
    val shownLines: Int = 0,
    /** Timeline rounds: the slot picked so far. */
    val slot: Int? = null,
    /** Cover rounds: the sharpness step on screen (see [Scoring.COVER_STEPS]). */
    val coverStep: Int = 0,
    /** Buzzer games: the team that pressed first, and the teams out for this song. */
    val buzzed: Int? = null,
    val lockedOut: Set<Int> = emptySet(),
    /** Music paused by the team (timeline). */
    val paused: Boolean = false,
    /**
     * Timeline: music still to hear; once it is over, the time left to place the card (-1: not yet).
     * Snippet: music left of the current listen, and the time left to answer, which only runs
     * while no music plays.
     */
    val listenLeftMs: Long = 0,
    val listenTotalMs: Long = 1,
    val answerLeftMs: Long = -1,
    val answerTotalMs: Long = 1,
    /** Timeline: the card is placed and the other teams may steal it. */
    val stealing: Boolean = false,
    val stealers: List<Int> = emptyList(),
)

class GameViewModel(private val app: AppContainer) : ViewModel() {

    private val prefs = app.context.getSharedPreferences("quiz", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    // ---------------------------------------------------------------- setup

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<GameConfig> = _config

    val folders = app.db.folders().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _decades = MutableStateFlow<List<YearBucket>>(emptyList())
    val decades: StateFlow<List<YearBucket>> = _decades
    private val _genres = MutableStateFlow<List<GenreCount>>(emptyList())
    val genres: StateFlow<List<GenreCount>> = _genres

    /** Songs matching the filter, or null while counting. */
    private val _poolSize = MutableStateFlow<Int?>(null)
    val poolSize: StateFlow<Int?> = _poolSize

    private val _starting = MutableStateFlow(false)
    val starting: StateFlow<Boolean> = _starting

    @OptIn(FlowPreview::class)
    private fun watchFilter() {
        viewModelScope.launch {
            // Again whenever the library changes (a sync in progress keeps adding songs).
            combine(_config.map { it.filter.folders }.distinctUntilChanged(), app.library.songCount) { f, _ -> f }.collect { f ->
                val songs = app.db.songs()
                _decades.value = songs.quizDecades(f.isEmpty(), f)
                _genres.value = songs.quizGenres(f.isEmpty(), f, 40)
            }
        }
        viewModelScope.launch {
            combine(_config.map { it.filter }.distinctUntilChanged(), app.library.songCount) { f, _ -> f }
                .debounce(250.milliseconds).collect { f ->
                _poolSize.value = app.db.songs().quizPoolSize(
                    f.folders.isEmpty(), f.folders, f.decades.isEmpty(), f.decades,
                    f.genres.isEmpty(), f.genres, f.starredOnly, f.musicBrainzOnly,
                )
            }
        }
        viewModelScope.launch {
            _config.debounce(500.milliseconds).collect { saveConfig(it) }
        }
    }

    fun updateConfig(block: (GameConfig) -> GameConfig) = _config.update(block)
    fun updateFilter(block: (SongFilter) -> SongFilter) = _config.update { it.copy(filter = block(it.filter)) }

    fun addTeam() = _config.update { c ->
        if (c.teams.size >= MAX_TEAMS) return@update c
        val defaults = defaultTeams()
        val usedColors = c.teams.map { it.color }.toSet()
        val usedEmojis = c.teams.map { it.emoji }.toSet()
        val pick = defaults.firstOrNull { it.color !in usedColors && it.emoji !in usedEmojis }
            ?: Team(defaults[c.teams.size].name, TEAM_EMOJIS.first { it !in usedEmojis }, TEAM_COLORS.first { it !in usedColors })
        c.copy(teams = c.teams + pick)
    }

    fun removeTeam(i: Int) = _config.update { c -> if (c.teams.size <= 1) c else c.copy(teams = c.teams.filterIndexed { j, _ -> j != i }) }
    fun updateTeam(i: Int, team: Team) = _config.update { c -> c.copy(teams = c.teams.toMutableList().also { it[i] = team }) }

    fun addRound(round: RoundConfig) = _config.update { it.copy(rounds = it.rounds + round) }
    fun updateRound(i: Int, round: RoundConfig) = _config.update { c -> c.copy(rounds = c.rounds.toMutableList().also { it[i] = round }) }
    fun removeRound(i: Int) = _config.update { c -> c.copy(rounds = c.rounds.filterIndexed { j, _ -> j != i }) }
    fun moveRound(from: Int, to: Int) = _config.update { c ->
        if (to !in c.rounds.indices) c else c.copy(rounds = c.rounds.toMutableList().also { it.add(to, it.removeAt(from)) })
    }

    // ---------------------------------------------------------------- excluded songs

    /** Songs never to use again (wrong year, a giveaway…). */
    private val _excluded = MutableStateFlow(prefs.getStringSet("excluded", emptySet()).orEmpty())
    val excluded: StateFlow<Set<String>> = _excluded

    private fun saveExcluded(ids: Set<String>) {
        _excluded.value = ids
        prefs.edit().putStringSet("excluded", ids).apply()
    }

    fun clearExcluded() = saveExcluded(emptySet())

    /**
     * Leaves the current song out of every game from now on. In year and timeline rounds
     * its year is what is wrong, so the turn is called off with no points.
     */
    fun excludeSong() {
        val s = _game.value ?: return
        saveExcluded(_excluded.value + s.song.id)
        if (s.roundConfig.challenge == Challenge.YEAR || s.roundConfig.challenge == Challenge.TIMELINE) {
            app.toast(app.context.getString(R.string.quiz_excluded_voided))
            award(emptyMap())
        } else app.toast(app.context.getString(R.string.quiz_excluded))
    }

    // ---------------------------------------------------------------- templates

    private val _templates = MutableStateFlow(loadTemplates())
    val templates: StateFlow<List<RoundTemplate>> = _templates

    private fun loadTemplates(): List<RoundTemplate> =
        prefs.getString("templates", null)?.let {
            runCatching { json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(RoundTemplate.serializer()), it) }.getOrNull()
        }.orEmpty()

    private fun saveTemplates(list: List<RoundTemplate>) {
        _templates.value = list
        prefs.edit().putString("templates", json.encodeToString(kotlinx.serialization.builtins.ListSerializer(RoundTemplate.serializer()), list)).apply()
    }

    /** Saves the current rounds as [name], replacing a template of the same name. */
    fun saveTemplate(name: String) {
        val clean = name.trim().take(30).ifEmpty { return }
        saveTemplates(_templates.value.filter { it.name != clean } + RoundTemplate(clean, _config.value.rounds))
    }

    fun deleteTemplate(t: RoundTemplate) = saveTemplates(_templates.value - t)

    fun applyRounds(rounds: List<RoundConfig>) = _config.update { it.copy(rounds = rounds) }

    private fun defaultTeams(): List<Team> {
        val names = app.context.resources.getStringArray(R.array.quiz_team_names)
        return DEFAULT_TEAMS.mapIndexed { i, t -> t.copy(name = names.getOrElse(i) { t.name }) }
    }

    private fun loadConfig(): GameConfig =
        prefs.getString("config", null)?.let { runCatching { json.decodeFromString(GameConfig.serializer(), it) }.getOrNull() }
            ?.takeIf { it.teams.isNotEmpty() }
            ?.let { it.copy(teams = it.teams.take(MAX_TEAMS)) }
            ?: GameConfig(teams = defaultTeams().take(2))

    private fun saveConfig(c: GameConfig) {
        prefs.edit().putString("config", json.encodeToString(GameConfig.serializer(), c)).apply()
    }

    // ---------------------------------------------------------------- game

    private val player = GamePlayer(app.context, app)

    private val _game = MutableStateFlow<GameState?>(null)
    val game: StateFlow<GameState?> = _game

    private val _question = MutableStateFlow(QuestionUi())
    val question: StateFlow<QuestionUi> = _question

    private var questionJob: Job? = null

    /** Where the current song starts (snippet start, or the chorus-ish part). */
    private var startPos = 0L

    init { watchFilter() }

    fun start() {
        val c = _config.value
        if (c.rounds.isEmpty() || c.teams.isEmpty() || _starting.value) return
        _starting.value = true
        viewModelScope.launch {
            try {
                val f = c.filter
                val excluded = _excluded.value
                val recent = prefs.getStringSet("recent", emptySet()).orEmpty() + excluded
                suspend fun query(exclude: Collection<String>, limit: Int) = app.db.songs().quizPool(
                    f.folders.isEmpty(), f.folders, f.decades.isEmpty(), f.decades,
                    f.genres.isEmpty(), f.genres, f.starredOnly, f.musicBrainzOnly, f.knownFirst, exclude, limit,
                ).map { it.toSong() }

                // Lyrics rounds need songs whose lyrics the server has: look for them first.
                val lyricNeed = c.rounds.filter { it.challenge == Challenge.LYRICS }.sumOf { c.songsIn(it) }
                var withLyrics = emptyList<Song>()
                if (lyricNeed > 0) {
                    var candidates = query(recent, LYRICS_CANDIDATES)
                    if (candidates.size < LYRICS_CANDIDATES) candidates = (candidates + query(excluded, LYRICS_CANDIDATES)).distinctBy { it.id }
                    withLyrics = findWithLyrics(spreadArtists(candidates), lyricNeed + SPARES)
                    if (withLyrics.size < lyricNeed) {
                        app.toast(app.context.getString(R.string.quiz_not_enough_lyrics, lyricNeed, withLyrics.size))
                        return@launch
                    }
                }
                val lyricIds = withLyrics.map { it.id }.toSet()

                val need = c.totalSongs - lyricNeed
                // Songs from recent games only if there are not enough others.
                var candidates = query(recent + lyricIds, (need + SPARES) * 3)
                if (candidates.size < need) candidates = query(lyricIds + excluded, (need + SPARES) * 3)
                val picked = spreadArtists(candidates).take(need + SPARES)
                val pool = picked.take(need).shuffled() + picked.drop(need)
                if (pool.size < need) {
                    app.toast(app.context.getString(R.string.quiz_not_enough, need, pool.size))
                    return@launch
                }

                // Deal: a first timeline card per team, then each round from its own pile.
                var general = pool
                var lyricPile = withLyrics.take(lyricNeed).shuffled()
                val starters = if (c.hasTimeline) general.take(c.teams.size).also { general = general.drop(it.size) } else emptyList()
                val coverAlbums = HashSet<String>()
                val rounds = c.rounds.map { r ->
                    val n = c.songsIn(r)
                    when (r.challenge) {
                        Challenge.LYRICS -> lyricPile.take(n).also { lyricPile = lyricPile.drop(n) }
                        // Covers: songs with artwork, one per album.
                        Challenge.COVER -> {
                            val picks = general.filter { it.coverArt != null && coverAlbums.add(it.albumId ?: it.id) }.take(n)
                            val chosen = picks.map { it.id }.toSet()
                            general = general.filter { it.id !in chosen }
                            picks
                        }
                        else -> general.take(n).also { general = general.drop(n) }
                    }
                }
                if (rounds.any { it.isEmpty() }) {
                    app.toast(app.context.getString(R.string.quiz_not_enough, need, pool.size))
                    return@launch
                }
                lyricSpares = withLyrics.drop(lyricNeed)
                rememberUsed(rounds.flatten() + starters)
                _game.value = GameEngine.start(c, rounds, starters, general)
            } finally {
                _starting.value = false
            }
        }
    }

    /** Lyrics found for the songs of this game. */
    private val lyricsCache = HashMap<String, org.arcania.data.api.StructuredLyrics>()
    private var lyricSpares = emptyList<Song>()

    /** The first [count] of [candidates] with usable lyrics, asking the server a few at a time. */
    private suspend fun findWithLyrics(candidates: List<Song>, count: Int): List<Song> {
        val found = mutableListOf<Song>()
        for (chunk in candidates.chunked(8)) {
            val results = kotlinx.coroutines.coroutineScope {
                chunk.map { song ->
                    async {
                        val lyrics = runCatching { app.api.lyrics(song) }.getOrDefault(emptyList())
                            .firstOrNull { l -> LyricsQuiz.pick(l, song.title, Difficulty.NORMAL) != null }
                        song to lyrics
                    }
                }.awaitAll()
            }
            results.forEach { (song, lyrics) ->
                if (lyrics != null && found.size < count) { lyricsCache[song.id] = lyrics; found += song }
            }
            if (found.size >= count) break
        }
        return found
    }

    /** Puts one song per artist first, so no artist dominates a game; keeps the query's order. */
    private fun spreadArtists(songs: List<Song>): List<Song> {
        val seen = HashSet<String>()
        val (fresh, repeats) = songs.partition { seen.add(it.artist?.lowercase().orEmpty()) }
        return fresh + repeats
    }

    /** Remembers the songs of this game so the next ones pick others first. */
    private fun rememberUsed(songs: List<Song>) {
        val old = prefs.getString("recent_list", "").orEmpty().split(',').filter { it.isNotBlank() }
        val list = (old + songs.map { it.id }).takeLast(RECENT_MEMORY)
        prefs.edit()
            .putString("recent_list", list.joinToString(","))
            .putStringSet("recent", list.toSet())
            .apply()
    }

    private fun set(s: GameState) {
        _game.value = s
    }

    private inline fun step(block: (GameState) -> GameState?) {
        val s = _game.value ?: return
        block(s)?.let(::set)
    }

    fun beginRound() {
        step(GameEngine::beginRound)
        prepareTurn()
    }

    /** Loads the turn's song where it will start, while the "ready" card is shown. */
    private fun prepareTurn() {
        val s = _game.value ?: return
        val r = s.roundConfig
        val duration = s.song.duration * 1000L
        var question = QuestionUi()
        startPos = when (r.challenge) {
            Challenge.SNIPPET -> Scoring.snippetStartMs(r.position, duration, snippetTimes().musicMs(r.difficulty), Random.nextFloat())
            Challenge.SLOWMO, Challenge.YEAR, Challenge.TIMELINE, Challenge.COVER -> (duration * 0.35).toLong()
            Challenge.LYRICS -> {
                val clue = lyricsCache[s.song.id]?.let { LyricsQuiz.pick(it, s.song.title, r.difficulty) }
                // Not expected (lyrics are checked when the game starts), but never loop.
                if (clue == null && lyricSpares.isNotEmpty()) { replaceSong(); return }
                val initial = LyricsQuiz.initialLines(r.difficulty)
                question = QuestionUi(loading = false, lyrics = clue?.lines.orEmpty(), shownLines = initial, multiplier = 1f)
                // On the reveal, the song plays from the first verse shown.
                clue?.startMs ?: (duration * 0.35).toLong()
            }
        }
        questionJob?.cancel()
        player.setSpeed(1f, false)
        player.load(s.song, startPos)
        _question.value = question
    }

    fun beginTurn() {
        val s = _game.value ?: return
        step(GameEngine::beginTurn)
        val r = s.roundConfig
        questionJob?.cancel()
        questionJob = viewModelScope.launch {
            when (r.challenge) {
                Challenge.SNIPPET -> runSnippet(r)
                Challenge.SLOWMO -> runSlowmo(r)
                Challenge.YEAR -> runYear(s)
                Challenge.TIMELINE -> runTimeline(r)
                // The verses are already on screen; the music waits for the reveal.
                Challenge.LYRICS -> { startClock(); if (s.config.stealsSnippets(r)) lyricsLoop() }
                Challenge.COVER -> { startClock(); _question.value = QuestionUi(loading = false); coverLoop(r) }
            }
        }
    }

    /** Starts the music; on failure swaps the song for a spare. Returns whether it plays. */
    private suspend fun startMusic(): Boolean {
        val ok = withTimeoutOrNull(LOAD_TIMEOUT) { player.playAndAwaitStart() } == true
        if (!ok) {
            player.pause()
            app.toast(app.context.getString(R.string.quiz_load_failed))
            replaceSong()
        }
        return ok
    }

    // The question's clock; it stops while a team that buzzed is answering.
    private var clockStart = 0L
    private var pausedAt = 0L
    private var pausedTotal = 0L

    private fun snippetTimes() = _game.value?.config?.snippetTimes ?: SnippetTimes.DEFAULT

    private fun startClock() { clockStart = System.currentTimeMillis(); pausedTotal = 0 }
    private fun elapsed() = System.currentTimeMillis() - clockStart - pausedTotal

    private suspend fun runSnippet(r: RoundConfig) {
        val length = snippetTimes().musicMs(r.difficulty)
        val answer = snippetTimes().answerMs(r.difficulty)
        if (!startMusic()) return
        startClock()
        _question.value = QuestionUi(
            loading = false, snippetPlaying = true,
            listenLeftMs = length, listenTotalMs = length,
            answerLeftMs = answer, answerTotalMs = answer,
        )
        snippetLoop(r)
    }

    /**
     * Two countdowns on one clock: the music left to hear, then the time left to answer.
     * Playing it again starts a new music countdown; the time to answer then carries on
     * from where it was, it is never given back.
     */
    private suspend fun snippetLoop(r: RoundConfig) {
        val times = snippetTimes()
        val length = times.musicMs(r.difficulty)
        var last = System.currentTimeMillis()
        while (true) {
            val q = _question.value
            if (q.called) return
            val now = System.currentTimeMillis()
            val dt = now - last
            last = now
            val next = if (q.snippetPlaying) {
                // How long the music plays: the snippet, longer with each "play more".
                val playFor = q.listenTotalMs
                val played = (player.position - startPos).coerceIn(0, playFor)
                val playing = played < playFor
                if (!playing) player.pause()
                q.copy(
                    snippetPlaying = playing,
                    listenLeftMs = playFor - played,
                    // Only music not heard before counts against the points.
                    heardMs = maxOf(q.heardMs, played),
                )
            } else {
                q.copy(answerLeftMs = (q.answerLeftMs - dt).coerceAtLeast(0))
            }
            val multiplier = Scoring.snippetMultiplier(
                heardMs = next.heardMs,
                thinkMs = next.answerTotalMs - next.answerLeftMs,
                musicMs = length * (next.extensions + 1),
                answerMs = next.answerTotalMs,
                extensions = next.extensions,
            )
            _question.value = next.copy(elapsedMs = elapsed(), multiplier = multiplier)
            if (!next.snippetPlaying && next.answerLeftMs == 0L) { reveal(Scoring.MIN_MULTIPLIER); return }
            delay(TICK)
        }
    }

    /** Snippet: plays the piece again, longer, for fewer points. The time to answer is not reset. */
    fun playMore() {
        val q = _question.value
        if (q.loading || q.called || q.snippetPlaying) return
        val r = _game.value?.roundConfig ?: return
        val playFor = snippetTimes().musicMs(r.difficulty) * (q.extensions + 2)
        _question.value = q.copy(
            extensions = q.extensions + 1,
            snippetPlaying = true,
            listenLeftMs = playFor,
            listenTotalMs = playFor,
        )
        player.seekTo(startPos)
        player.play()
    }

    private suspend fun runSlowmo(r: RoundConfig) {
        player.setSpeed(Scoring.slowmoStartSpeed(r.difficulty), r.tape)
        if (!startMusic()) return
        startClock()
        slowmoLoop(r)
    }

    private suspend fun slowmoLoop(r: RoundConfig) {
        val total = Scoring.slowmoRampMs(r.difficulty) + Scoring.SLOWMO_TAIL_MS
        while (true) {
            val q = _question.value
            if (q.called) return
            val elapsed = elapsed()
            val speed = Scoring.slowmoSpeed(elapsed, r.difficulty)
            player.setSpeed(speed, r.tape)
            _question.value = q.copy(
                loading = false, elapsedMs = elapsed, windowMs = total, speed = speed,
                multiplier = Scoring.slowmoMultiplier(elapsed, r.difficulty),
            )
            if (elapsed >= total) { reveal(Scoring.MIN_MULTIPLIER); return }
            delay(TICK)
        }
    }

    /** Lyrics: only keeps the clock on screen, for the moment the others may steal. */
    private suspend fun lyricsLoop() {
        while (true) {
            val q = _question.value
            if (q.called) return
            _question.value = q.copy(elapsedMs = elapsed())
            delay(TICK)
        }
    }

    /** Timeline: the music plays for a while (pauses keep what is left), then the clock to place it. */
    private suspend fun runTimeline(r: RoundConfig) {
        val listen = r.listenSeconds * 1000L
        if (!startMusic()) return
        _question.update {
            it.copy(loading = false, listenLeftMs = listen, listenTotalMs = listen, answerTotalMs = r.answerSeconds * 1000L)
        }
        timelineLoop(r)
    }

    private suspend fun timelineLoop(r: RoundConfig) {
        var last = System.currentTimeMillis()
        while (true) {
            val q = _question.value
            if (q.stealing) return
            val now = System.currentTimeMillis()
            val dt = now - last
            last = now
            if (q.answerLeftMs < 0) {
                if (!q.paused) {
                    val left = q.listenLeftMs - dt
                    _question.value = if (left > 0) q.copy(listenLeftMs = left) else {
                        // The music is over for good: now the clock to answer.
                        player.pause()
                        q.copy(listenLeftMs = 0, paused = true, answerLeftMs = r.answerSeconds * 1000L)
                    }
                }
            } else {
                val left = q.answerLeftMs - dt
                if (left <= 0) {
                    _question.value = q.copy(answerLeftMs = 0)
                    placeCard()
                    return
                }
                _question.value = q.copy(answerLeftMs = left)
            }
            delay(TICK)
        }
    }

    /** Cover: sharper step by step; no music until the reveal. */
    private suspend fun coverLoop(r: RoundConfig) {
        val total = Scoring.coverWindowMs(r.difficulty)
        while (true) {
            val q = _question.value
            if (q.called) return
            val elapsed = elapsed()
            _question.value = q.copy(
                elapsedMs = elapsed, windowMs = total,
                coverStep = Scoring.coverStep(elapsed, r.difficulty),
                multiplier = Scoring.coverMultiplier(elapsed, r.difficulty),
            )
            if (elapsed >= total) { reveal(Scoring.MIN_MULTIPLIER); return }
            delay(TICK)
        }
    }

    private suspend fun runYear(s: GameState) {
        val year = s.song.year ?: 0
        val maxYear = Calendar.getInstance().get(Calendar.YEAR)
        _question.value = QuestionUi(
            loading = true,
            yearChoices = if (s.roundConfig.yearMode == YearMode.CHOICES) Scoring.yearChoices(year, maxYear) else emptyList(),
        )
        if (!startMusic()) return
        _question.update { it.copy(loading = false) }
    }

    /** Lyrics: one more verse, for fewer points. */
    fun moreLines() {
        val q = _question.value
        val r = _game.value?.roundConfig ?: return
        if (q.called || q.shownLines >= q.lyrics.size) return
        val shown = q.shownLines + 1
        _question.value = q.copy(shownLines = shown, multiplier = LyricsQuiz.multiplier(shown, LyricsQuiz.initialLines(r.difficulty)))
    }

    /** Typed answer from [team]: compared with the song, then the answer is shown. */
    fun submitTyped(team: Int, title: String, artist: String) {
        val s = _game.value ?: return
        val song = s.song
        val typed = TypedAnswer(
            team, title.trim(), artist.trim(),
            titleOk = AnswerMatcher.matches(title, answerTitle(s)),
            artistOk = AnswerMatcher.matchesArtist(artist, song.artist, song.artists?.map { it.name }.orEmpty()),
        )
        revealAnswer(typed)
    }

    /**
     * Spoken answer from [team]: every transcription the recogniser offers is checked for the
     * title and the artist anywhere in it ("bohemian rhapsody de queen").
     */
    fun submitSpoken(team: Int, heard: List<String>) {
        val s = _game.value ?: return
        val song = s.song
        val others = song.artists?.map { it.name }.orEmpty()
        val titleOk = heard.any { AnswerMatcher.mentions(it, answerTitle(s)) }
        val artistOk = heard.any { AnswerMatcher.mentionsArtist(it, song.artist, others) }
        val best = heard.firstOrNull { AnswerMatcher.mentions(it, answerTitle(s)) || AnswerMatcher.mentionsArtist(it, song.artist, others) }
            ?: heard.firstOrNull().orEmpty()
        revealAnswer(TypedAnswer(team, best, best, titleOk, artistOk, heard = best))
    }

    private fun revealAnswer(typed: TypedAnswer) {
        questionJob?.cancel()
        step { if (it.phase == Phase.Question) GameEngine.reveal(it, Phase.Reveal(_question.value.multiplier, typed = typed)) else null }
        player.setSpeed(1f, false)
        player.play()
    }

    /** What the "title" answer is: the album for covers, the song's title otherwise. */
    private fun answerTitle(s: GameState): String =
        if (s.roundConfig.challenge == Challenge.COVER) s.song.album.orEmpty() else s.song.title

    // ---------------------------------------------------------------- buzzer

    /** Buzzer games: [team] pressed its button. The first one answers; the clock stops. */
    fun buzz(team: Int) {
        val q = _question.value
        val s = _game.value ?: return
        if (q.called || q.buzzed != null || team in q.lockedOut) return
        if (s.config.turnMode != TurnMode.BUZZER) {
            // Stealing: only the other teams, once the team whose turn it is had its time.
            val r = s.roundConfig
            if (!s.config.stealsSnippets(r) || team == s.team || q.elapsedMs < r.stealAfterSeconds * 1000L) return
        }
        callAnswer()
        _question.update { it.copy(buzzed = team) }
    }

    /** Buzzer games: the judge says whether the team that buzzed got it. */
    fun buzzerVerdict(correct: Boolean) {
        val s = _game.value ?: return
        val q = _question.value
        val team = q.buzzed ?: return
        if (correct) {
            questionJob?.cancel()
            step { if (it.phase == Phase.Question) GameEngine.reveal(it, Phase.Reveal(q.multiplier, buzzer = team)) else null }
            player.setSpeed(1f, false)
            player.play()
            return
        }
        val out = q.lockedOut + team
        // With buzzers, when every team missed there is nobody left; when stealing, the team
        // whose turn it is can still answer.
        if (s.config.turnMode == TurnMode.BUZZER && out.size >= s.config.teams.size) {
            // Nobody left to try.
            _question.update { it.copy(lockedOut = out) }
            reveal(q.multiplier)
            return
        }
        // The others carry on from where it stopped.
        pausedTotal += System.currentTimeMillis() - pausedAt
        _question.value = q.copy(called = false, buzzed = null, lockedOut = out)
        val r = s.roundConfig
        if (r.challenge == Challenge.SLOWMO || (r.challenge == Challenge.SNIPPET && q.snippetPlaying)) player.play()
        questionJob = viewModelScope.launch {
            when (r.challenge) {
                Challenge.SNIPPET -> snippetLoop(r)
                Challenge.SLOWMO -> slowmoLoop(r)
                Challenge.COVER -> coverLoop(r)
                Challenge.LYRICS -> lyricsLoop()
                else -> Unit
            }
        }
    }

    fun pickSlot(slot: Int) = _question.update { it.copy(slot = slot) }

    /**
     * Timeline: the team settles on the slot picked (or ran out of time). If anyone can still
     * steal, they get the chance before the answer is shown.
     */
    fun placeCard() {
        val s = _game.value ?: return
        val q = _question.value
        if (s.phase != Phase.Question || q.stealing) return
        val timeUp = q.answerLeftMs == 0L
        if (q.slot == null && !timeUp) return
        questionJob?.cancel()
        val canSteal = s.steals.withIndex().any { (team, left) -> team != s.team && left > 0 }
        if (canSteal) _question.value = q.copy(stealing = true)
        else revealTimeline()
    }

    /** Timeline: [team] spends a steal on this card. */
    fun steal(team: Int) {
        val q = _question.value
        if (!q.stealing || team in q.stealers) return
        set(GameEngine.spendSteal(_game.value ?: return, team) ?: return)
        _question.value = q.copy(stealers = q.stealers + team)
    }

    /** Timeline: shows where the card really goes, with the music on. */
    fun revealTimeline() {
        val q = _question.value
        step { if (it.phase == Phase.Question) GameEngine.place(it, q.slot, q.stealers) else null }
        player.play()
    }

    /** Timeline: closes the turn; a card that fits joins the team's timeline. */
    /**
     * Timeline: closes the turn. A card that fits joins the team's timeline; one that does not
     * goes to the stealer who named most of title, artist and year ([stealCorrect]).
     */
    fun awardTimeline(bonus: Boolean, stealCorrect: Map<Int, Int> = emptyMap()) {
        val s = _game.value ?: return
        val reveal = s.phase as? Phase.Reveal ?: return
        val team = s.team ?: return
        val winner = if (reveal.fits) team else Scoring.stealWinner(stealCorrect)
        if (winner == null) { award(emptyMap()); return }
        set(GameEngine.addToTimeline(s, winner, s.song))
        award(mapOf(winner to Scoring.TIMELINE_POINTS + if (bonus && winner == team) Scoring.TIMELINE_BONUS else 0))
    }

    /** Someone has the answer: stop the clock and the music. */
    fun callAnswer() {
        val q = _question.value
        val silent = _game.value?.roundConfig?.challenge.let { it == Challenge.LYRICS || it == Challenge.COVER }
        if ((q.loading && !silent) || q.called) return
        _question.value = q.copy(called = true)
        pausedAt = System.currentTimeMillis()
        questionJob?.cancel()
        player.pause()
    }

    /** Shows the answer. */
    fun showAnswer() {
        val q = _question.value
        if (!q.called) callAnswer()
        reveal(_question.value.multiplier)
    }

    /** Year rounds: [team]'s guess. Once every team that answers has one, the answer is shown. */
    fun guessYear(team: Int, year: Int) {
        val s = _game.value ?: return
        val guesses = _question.value.yearGuesses + (team to year)
        _question.update { it.copy(yearGuesses = guesses) }
        if (s.answering.all { it in guesses }) {
            questionJob?.cancel()
            set(GameEngine.reveal(s, yearGuesses = guesses))
            player.setSpeed(1f, false)
            player.play()
        }
    }

    private fun reveal(multiplier: Float) {
        step { if (it.phase == Phase.Question) GameEngine.reveal(it, multiplier) else null }
        // Hear the song properly while the judge decides.
        player.setSpeed(1f, false)
        player.play()
    }

    fun award(awards: Map<Int, Int>) {
        step { GameEngine.award(it, awards) }
        val s = _game.value ?: return
        when (s.phase) {
            Phase.Ready -> prepareTurn()
            else -> player.pause()
        }
    }

    fun nextRound() = step(GameEngine::nextRound)

    /** Swaps the song of this turn for another one (it will not load, it is a giveaway…). */
    fun replaceSong() {
        val s = _game.value ?: return
        questionJob?.cancel()
        val from = if (s.phase == Phase.Question) s else s.copy(phase = Phase.Ready)
        val lyricSpare = lyricSpares.firstOrNull().takeIf { s.roundConfig.challenge == Challenge.LYRICS }
        val next = if (lyricSpare != null) {
            lyricSpares = lyricSpares.drop(1)
            GameEngine.replaceSongWith(from, lyricSpare)
        } else if (s.roundConfig.challenge == Challenge.LYRICS) null
        else GameEngine.replaceSong(from)
        if (next == null) {
            app.toast(app.context.getString(R.string.quiz_no_spares))
            set(s.copy(phase = Phase.Ready))
        } else set(next)
        prepareTurn()
    }

    fun finishEarly() {
        questionJob?.cancel()
        player.pause()
        step(GameEngine::finish)
    }

    /** Back to the setup screen. */
    fun quit() {
        questionJob?.cancel()
        player.pause()
        _game.value = null
    }

    fun playAgain() {
        quit()
        start()
    }

    fun togglePlayback() {
        val q = _question.value
        val timeline = _game.value?.let { it.phase == Phase.Question && it.roundConfig.challenge == Challenge.TIMELINE } == true
        if (timeline) {
            // Only while there is music left to hear.
            if (q.answerLeftMs >= 0 || q.stealing) return
            if (q.paused) player.play() else player.pause()
            _question.value = q.copy(paused = !q.paused)
            return
        }
        if (player.isPlaying) player.pause() else player.play()
    }

    override fun onCleared() {
        questionJob?.cancel()
        player.release()
    }

    private companion object {
        const val SPARES = 8
        const val RECENT_MEMORY = 400
        /** Songs whose lyrics are checked, at most, to fill the lyrics rounds. */
        const val LYRICS_CANDIDATES = 120
        val TICK = 100.milliseconds
        val LOAD_TIMEOUT = 20.seconds
    }
}
