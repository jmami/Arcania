package org.arcania.game

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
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
    /** Total time of the question (snippet + time to answer, or the slow-motion ramp + tail). */
    val windowMs: Long = 1,
    val multiplier: Float = 1f,
    /** Snippet: the music is still playing. */
    val snippetPlaying: Boolean = false,
    val extensions: Int = 0,
    val speed: Float = 1f,
    /** Someone called the answer: the clock is stopped. */
    val called: Boolean = false,
    val yearChoices: List<Int> = emptyList(),
    val yearGuesses: Map<Int, Int> = emptyMap(),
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
                    f.genres.isEmpty(), f.genres, f.starredOnly,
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
        if (c.teams.size >= TEAM_COLORS.size) return@update c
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

    private fun defaultTeams(): List<Team> {
        val names = app.context.resources.getStringArray(R.array.quiz_team_names)
        return DEFAULT_TEAMS.mapIndexed { i, t -> t.copy(name = names.getOrElse(i) { t.name }) }
    }

    private fun loadConfig(): GameConfig =
        prefs.getString("config", null)?.let { runCatching { json.decodeFromString(GameConfig.serializer(), it) }.getOrNull() }
            ?.takeIf { it.teams.isNotEmpty() }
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
                val need = c.totalSongs
                val recent = prefs.getStringSet("recent", emptySet()).orEmpty()
                suspend fun query(exclude: Collection<String>) = app.db.songs().quizPool(
                    f.folders.isEmpty(), f.folders, f.decades.isEmpty(), f.decades,
                    f.genres.isEmpty(), f.genres, f.starredOnly, f.knownFirst, exclude, (need + SPARES) * 3,
                ).map { it.toSong() }
                // Songs from recent games only if there are not enough others.
                var candidates = query(recent)
                if (candidates.size < need) candidates = query(emptyList())
                val picked = spreadArtists(candidates).take(need + SPARES)
                val pool = picked.take(need).shuffled() + picked.drop(need)
                if (pool.size < need) {
                    app.toast(app.context.getString(R.string.quiz_not_enough, need, pool.size))
                    return@launch
                }
                rememberUsed(pool.take(need))
                _game.value = GameEngine.start(c, pool)
            } finally {
                _starting.value = false
            }
        }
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
        startPos = when (r.challenge) {
            Challenge.SNIPPET -> Scoring.snippetStartMs(r.position, duration, Scoring.snippetMs(r.difficulty), Random.nextFloat())
            Challenge.SLOWMO, Challenge.YEAR -> (duration * 0.35).toLong()
        }
        questionJob?.cancel()
        player.setSpeed(1f, false)
        player.load(s.song, startPos)
        _question.value = QuestionUi()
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

    private suspend fun runSnippet(r: RoundConfig) {
        val length = Scoring.snippetMs(r.difficulty)
        val answer = Scoring.answerMs(r.difficulty)
        if (!startMusic()) return
        val t0 = System.currentTimeMillis()
        _question.value = QuestionUi(loading = false, snippetPlaying = true, windowMs = length + answer)
        while (true) {
            val q = _question.value
            if (q.called) return
            val elapsed = System.currentTimeMillis() - t0
            // How long the music plays: the snippet, longer with each "play more".
            val playFor = length * (q.extensions + 1)
            val playing = q.snippetPlaying && player.position - startPos < playFor
            if (q.snippetPlaying && !playing) player.pause()
            val multiplier = Scoring.snippetMultiplier(elapsed, q.windowMs, q.extensions)
            _question.value = q.copy(elapsedMs = elapsed, multiplier = multiplier, snippetPlaying = playing)
            if (elapsed >= q.windowMs) { reveal(Scoring.MIN_MULTIPLIER); return }
            delay(TICK)
        }
    }

    /** Snippet: plays the piece again, longer, for fewer points. */
    fun playMore() {
        val q = _question.value
        if (q.loading || q.called || q.snippetPlaying) return
        val r = _game.value?.roundConfig ?: return
        val length = Scoring.snippetMs(r.difficulty)
        _question.value = q.copy(
            extensions = q.extensions + 1,
            snippetPlaying = true,
            // The time to answer grows by what the music now takes.
            windowMs = q.windowMs + length * (q.extensions + 2),
        )
        player.seekTo(startPos)
        player.play()
    }

    private suspend fun runSlowmo(r: RoundConfig) {
        val total = Scoring.slowmoRampMs(r.difficulty) + Scoring.SLOWMO_TAIL_MS
        player.setSpeed(Scoring.slowmoStartSpeed(r.difficulty), r.tape)
        if (!startMusic()) return
        val t0 = System.currentTimeMillis()
        while (true) {
            val q = _question.value
            if (q.called) return
            val elapsed = System.currentTimeMillis() - t0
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

    /** Someone has the answer: stop the clock and the music. */
    fun callAnswer() {
        val q = _question.value
        if (q.loading || q.called) return
        _question.value = q.copy(called = true)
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
        val next = GameEngine.replaceSong(if (s.phase == Phase.Question) s else s.copy(phase = Phase.Ready))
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

    fun togglePlayback() { if (player.isPlaying) player.pause() else player.play() }

    override fun onCleared() {
        questionJob?.cancel()
        player.release()
    }

    private companion object {
        const val SPARES = 8
        const val RECENT_MEMORY = 400
        val TICK = 100.milliseconds
        val LOAD_TIMEOUT = 20.seconds
    }
}
