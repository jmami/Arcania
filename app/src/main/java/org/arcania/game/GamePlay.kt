package org.arcania.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asImageBitmap
import coil3.request.allowHardware
import coil3.toBitmap
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.key
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import org.arcania.R
import org.arcania.ui.components.CoverArt
import java.util.Calendar

/*
 * Music quiz: the game itself, one screen whose content follows the phase.
 */

@Composable
fun GamePlayScreen(vm: GameViewModel, state: GameState) {
    var confirmQuit by remember { mutableStateOf(false) }
    BackHandler { confirmQuit = true }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // Landscape on request: the phone lies on the table between the teams.
    val activity = LocalContext.current.findActivity()
    DisposableEffect(state.config.landscape) {
        activity?.requestedOrientation =
            if (state.config.landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose {
            // Not while rotating: the new screen asks for it again.
            if (activity?.isChangingConfigurations == false) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    val colors = state.roundConfig.challenge.colors
    val q by vm.question.collectAsState()
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .background(Brush.verticalGradient(0f to colors[0].copy(alpha = 0.35f), 0.6f to Color.Transparent))
    ) {
      val wide = maxWidth > maxHeight
      CompositionLocalProvider(LocalWide provides wide) {
        org.arcania.ui.common.StatusBarColor(Color.Transparent)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TopRow(state, onClose = { confirmQuit = true }) }
                    Scoreboard(state, Modifier.widthIn(max = 560.dp).padding(top = 8.dp))
                }
            } else {
                TopRow(state, onClose = { confirmQuit = true })
                Scoreboard(state)
            }
            BuzzerArena(state, q, buzzerTeams(state), wide, vm::buzz, Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = state.phase to (state.round to state.turn),
                transitionSpec = { (fadeIn(tween(300)) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(tween(200)) },
                contentKey = { (phase, pos) -> phase::class to pos },
                label = "phase",
                modifier = Modifier.fillMaxSize(),
            ) { (phase, _) ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when (phase) {
                        Phase.RoundIntro -> RoundIntro(state, vm::beginRound)
                        Phase.Ready -> ReadyCard(state, vm::beginTurn)
                        Phase.Question -> QuestionCard(vm, state)
                        is Phase.Reveal -> RevealCard(vm, state, phase)
                        Phase.RoundEnd -> SplitCard(visual = {
                            Text(stringResource(R.string.quiz_round_over, state.round + 1), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(20.dp))
                            Standings(state)
                        }) {
                            Spacer(Modifier.height(24.dp))
                            Button(onClick = vm::nextRound, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                                Text(stringResource(R.string.quiz_next_round), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Phase.GameOver -> GameOver(state, vm::playAgain, vm::quit)
                    }
                }
            }
            }
        }
        // Celebrations over everything.
        val reveal = state.phase as? Phase.Reveal
        val outcome = reveal?.let { revealOutcome(state, it) }
        LaunchedEffect(reveal) {
            when (outcome) {
                true -> view.buzz(Buzz.RIGHT)
                false -> view.buzz(Buzz.WRONG)
                null -> Unit
            }
        }
        if (outcome == true) {
            val accent = state.roundConfig.challenge.colors
            Confetti(ConfettiColors + accent, key = state.round to state.turn, burst = true, count = 70, durationMs = 2200)
        }
        if (state.phase == Phase.GameOver) Confetti(ConfettiColors, key = "gameover", count = 160, durationMs = 5000)
      }
    }

    if (confirmQuit) {
        AlertDialog(
            onDismissRequest = { confirmQuit = false },
            title = { Text(stringResource(R.string.quiz_quit_title)) },
            text = { Text(stringResource(R.string.quiz_quit_text)) },
            confirmButton = {
                TextButton(onClick = { confirmQuit = false; vm.finishEarly() }) { Text(stringResource(R.string.quiz_finish_now)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmQuit = false; vm.quit() }) { Text(stringResource(R.string.quiz_discard)) }
                    TextButton(onClick = { confirmQuit = false }) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
    }
}

/**
 * Whether a reveal is a clear success (true), a clear miss (false) or up to the judge (null):
 * a fitting timeline card, a fully right typed or spoken answer, a buzzer judged right.
 */
private fun revealOutcome(state: GameState, r: Phase.Reveal): Boolean? = when {
    state.roundConfig.challenge == Challenge.TIMELINE -> r.fits
    r.buzzer != null -> true
    r.typed != null -> when {
        r.typed.titleOk && r.typed.artistOk -> true
        !r.typed.titleOk && !r.typed.artistOk -> false
        else -> null
    }
    else -> null
}

@Composable
private fun TopRow(state: GameState, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.quiz_quit_title)) }
        Column(Modifier.weight(1f)) {
            Text(
                if (state.phase == Phase.GameOver) stringResource(R.string.quiz_final_standings)
                else stringResource(R.string.quiz_round_n, state.round + 1, state.config.rounds.size) + " · " + state.roundConfig.challenge.label(),
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.phase !in listOf(Phase.GameOver, Phase.RoundIntro, Phase.RoundEnd)) {
                Text(
                    stringResource(R.string.quiz_song_n, state.turn + 1, state.roundSongs.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Scoreboard(state: GameState, modifier: Modifier = Modifier) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.padding(bottom = 8.dp),
    ) {
        itemsIndexed(state.config.teams) { i, team ->
            val active = state.team == i && state.phase !in listOf(Phase.RoundEnd, Phase.GameOver, Phase.RoundIntro)
            val score by animateFloatAsState(state.scores[i].toFloat(), tween(700), label = "score")
            val color = Color(team.color)
            val pop = rememberScorePop(state.scores[i])
            // "+N" next to the score for a moment after it goes up.
            val last = remember { intArrayOf(state.scores[i]) }
            var gain by remember { mutableStateOf(0) }
            LaunchedEffect(state.scores[i]) {
                val delta = state.scores[i] - last[0]
                last[0] = state.scores[i]
                if (delta > 0) { gain = delta; kotlinx.coroutines.delay(1800); gain = 0 }
            }
            Surface(
                shape = CircleShape,
                modifier = Modifier.scale(pop),
                color = if (active) color.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (active) BorderStroke(2.dp, color) else null,
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(team.emoji, fontSize = 18.sp)
                    Text(
                        team.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp).widthIn(max = 96.dp),
                    )
                    Text("${score.toInt()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = gain > 0,
                        enter = fadeIn() + androidx.compose.animation.slideInVertically { it },
                        exit = fadeOut() + androidx.compose.animation.slideOutVertically { -it },
                    ) {
                        var shown by remember { mutableStateOf(0) }
                        if (gain > 0) shown = gain
                        Text(
                            "+$shown", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                            color = Color(0xFF34D399), modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- layout

/** Whether the screen is wider than tall: question screens split in two columns. */
private val LocalWide = staticCompositionLocalOf { false }

private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * A question or answer screen: [visual] (the ring, the cover, the verses) and [controls].
 * Stacked when the screen is tall; side by side when it is wide.
 */
@Composable
private fun SplitCard(
    visual: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
    controls: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    if (!LocalWide.current) {
        CardColumn { visual(); controls() }
        return
    }
    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = visual,
        )
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = controls,
        )
    }
}

/** The teams with a buzzer on screen right now: all of them in buzzer games, the others when stealing. */
private fun buzzerTeams(state: GameState): List<Int> {
    val r = state.roundConfig
    if (state.phase != Phase.Question || !r.challenge.namesTheSong) return emptyList()
    return when {
        state.config.turnMode == TurnMode.BUZZER -> state.config.teams.indices.toList()
        state.config.stealsSnippets(r) -> state.config.teams.indices.filter { it != state.team }
        else -> emptyList()
    }
}

/**
 * Buzzers along the short sides of the screen, facing the teams around a phone lying on the
 * table: top and bottom when it is upright, left and right when it is on its side. Up to two
 * per side; [content] goes in the middle.
 */
@Composable
private fun BuzzerArena(
    state: GameState,
    q: QuestionUi,
    teams: List<Int>,
    wide: Boolean,
    onBuzz: (Int) -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    if (teams.isEmpty()) { Box(modifier) { content() }; return }
    val far = teams.filterIndexed { i, _ -> i % 2 == 1 }
    val near = teams.filterIndexed { i, _ -> i % 2 == 0 }
    if (wide) {
        Row(modifier) {
            if (far.isNotEmpty()) BuzzerStrip(state, q, far, 90, onBuzz, Modifier.width(128.dp).fillMaxHeight())
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            if (near.isNotEmpty()) BuzzerStrip(state, q, near, -90, onBuzz, Modifier.width(128.dp).fillMaxHeight())
        }
    } else {
        Column(modifier) {
            if (far.isNotEmpty()) BuzzerStrip(state, q, far, 180, onBuzz, Modifier.fillMaxWidth().height(112.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            if (near.isNotEmpty()) BuzzerStrip(state, q, near, 0, onBuzz, Modifier.fillMaxWidth().height(112.dp))
        }
    }
}

/** One side's buzzers, their labels turned by [rotation] degrees to face that side. */
@Composable
private fun BuzzerStrip(state: GameState, q: QuestionUi, teams: List<Int>, rotation: Int, onBuzz: (Int) -> Unit, modifier: Modifier) {
    val view = LocalView.current
    val vertical = rotation == 90 || rotation == -90
    val r = state.roundConfig
    // When stealing, the buzzers wake up once the team whose turn it is had its time.
    val opensInMs = if (state.config.turnMode == TurnMode.BUZZER) 0L
    else (r.stealAfterSeconds * 1000L - q.elapsedMs).coerceAtLeast(0)
    @Composable fun button(i: Int, m: Modifier) {
        val team = state.config.teams[i]
        val out = i in q.lockedOut
        val ready = !q.loading && !q.called && !out && opensInMs == 0L
        val pressed = q.buzzed == i
        Surface(
            onClick = { view.buzz(Buzz.PRESS); onBuzz(i) },
            enabled = ready,
            shape = RoundedCornerShape(24.dp),
            color = Color(team.color).copy(alpha = if (ready || pressed) 0.92f else 0.18f),
            contentColor = if (ready || pressed) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
            border = if (pressed) BorderStroke(4.dp, Color.White) else null,
            modifier = m.padding(6.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.rotateContent(rotation), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(if (out) "✗" else team.emoji, fontSize = 30.sp)
                    Text(team.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (opensInMs > 0 && !out) {
                        Text(stringResource(R.string.quiz_buzz_in, ((opensInMs + 999) / 1000).toInt()), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
    if (vertical) Column(modifier) { teams.forEach { button(it, Modifier.weight(1f).fillMaxWidth()) } }
    else Row(modifier) { teams.forEach { button(it, Modifier.weight(1f).fillMaxHeight()) } }
}

/** Turns the content by a multiple of 90 degrees, swapping width and height for a quarter turn. */
private fun Modifier.rotateContent(degrees: Int): Modifier = when (degrees.mod(180)) {
    0 -> if (degrees == 0) this else rotate(degrees.toFloat())
    else -> layout { measurable, constraints ->
        val placeable = measurable.measure(
            androidx.compose.ui.unit.Constraints(
                minWidth = constraints.minHeight, maxWidth = constraints.maxHeight,
                minHeight = constraints.minWidth, maxHeight = constraints.maxWidth,
            )
        )
        layout(placeable.height, placeable.width) {
            placeable.place(-(placeable.width - placeable.height) / 2, (placeable.width - placeable.height) / 2)
        }
    }.rotate(degrees.toFloat())
}

// ---------------------------------------------------------------- phases

@Composable
private fun CardColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

@Composable
private fun ChallengeBadge(challenge: Challenge, size: Int = 96) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(challenge.colors)),
        contentAlignment = Alignment.Center,
    ) { Icon(challenge.icon, null, tint = Color.White, modifier = Modifier.size((size / 2).dp)) }
}

@Composable
private fun RoundIntro(state: GameState, onStart: () -> Unit) {
    val r = state.roundConfig
    SplitCard(visual = {
        ChallengeBadge(r.challenge, if (LocalWide.current) 96 else 112)
        Text(
            stringResource(R.string.quiz_round_n, state.round + 1, state.config.rounds.size),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(r.challenge.label(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Text(r.summary(state.config.turnMode), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
    }) {
        Text(r.challenge.rules(), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 20.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(stringResource(R.string.quiz_start_round), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun TeamHeadline(state: GameState) {
    val team = state.team?.let { state.config.teams[it] }
    if (team != null) {
        Text(team.emoji, fontSize = 72.sp)
        Text(stringResource(R.string.quiz_turn_of, team.name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color(team.color), textAlign = TextAlign.Center)
    } else {
        Text("🎶", fontSize = 72.sp)
        Text(stringResource(R.string.quiz_everyone), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

private fun startIcon(c: Challenge) = when (c) {
    Challenge.LYRICS -> Icons.Rounded.Lyrics
    Challenge.COVER -> Icons.Rounded.Image
    else -> Icons.Rounded.PlayArrow
}

@Composable
private fun startLabel(c: Challenge) = stringResource(
    when (c) {
        Challenge.LYRICS -> R.string.quiz_show_lyrics
        Challenge.COVER -> R.string.quiz_show_cover
        else -> R.string.quiz_listen
    }
)

@Composable
private fun ReadyCard(state: GameState, onPlay: () -> Unit) {
    SplitCard(visual = { TeamHeadline(state) }) {
        Spacer(Modifier.height(if (LocalWide.current) 0.dp else 40.dp))
        Box(
            Modifier
                .size(if (LocalWide.current) 120.dp else 140.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(state.roundConfig.challenge.colors))
                .then(Modifier),
            contentAlignment = Alignment.Center,
        ) {
            IconButton(onClick = onPlay, modifier = Modifier.fillMaxSize()) {
                Icon(startIcon(state.roundConfig.challenge), startLabel(state.roundConfig.challenge), tint = Color.White, modifier = Modifier.size(80.dp))
            }
        }
        Text(startLabel(state.roundConfig.challenge), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        // No "another song" here: nothing has played yet, so nobody can tell it is a bad one.
    }
}

/** Snippet ring once the music stops: the time to answer, as in the timeline's clock. */
private val SNIPPET_ANSWER_COLOR = Color(0xFFF87171)

/**
 * Share of a countdown left, moved on every frame instead of only when [leftMs] is updated
 * (every tick), so that short countdowns of a second or two run smoothly. It never goes back up
 * within a [phase], and it runs ahead of the last update only for a moment, so it waits if
 * the music stalls.
 */
@Composable
private fun smoothCountdown(leftMs: Long, totalMs: Long, running: Boolean, phase: Any): Float {
    val total = totalMs.coerceAtLeast(1).toFloat()
    var shown by remember(phase) { mutableFloatStateOf((leftMs / total).coerceIn(0f, 1f)) }
    LaunchedEffect(phase, leftMs, running) {
        val target = (leftMs / total).coerceIn(0f, 1f)
        shown = if (running) minOf(shown, target) else target
        if (!running) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { now ->
                val ahead = (now - start).coerceAtMost(SMOOTH_AHEAD_MS)
                shown = minOf(shown, ((leftMs - ahead) / total).coerceIn(0f, 1f))
            }
        }
    }
    return shown
}

/** How far the smoothed ring may run ahead of the last update: a little over one tick. */
private const val SMOOTH_AHEAD_MS = 150L

@Composable
private fun QuestionCard(vm: GameViewModel, state: GameState) {
    val q by vm.question.collectAsState()
    when (state.roundConfig.challenge) {
        Challenge.YEAR -> { YearQuestion(vm, state, q); return }
        Challenge.TIMELINE -> { TimelineQuestion(vm, state, q); return }
        Challenge.LYRICS -> { LyricsQuestion(vm, state, q); return }
        Challenge.COVER -> { CoverQuestion(vm, state, q); return }
        Challenge.SNIPPET, Challenge.SLOWMO -> Unit
    }
    val r = state.roundConfig
    val potential = Scoring.points(Scoring.TITLE_POINTS, q.multiplier) + Scoring.points(Scoring.ARTIST_POINTS, q.multiplier)
    SplitCard(visual = {
        Box(Modifier.size(if (LocalWide.current) 200.dp else 240.dp), contentAlignment = Alignment.Center) {
            val snippet = r.challenge == Challenge.SNIPPET
            // Snippet: the ring empties with the music left, then fills up again in another colour
            // and empties with the time to answer. Elsewhere it empties as the time runs out.
            val answering = snippet && !q.snippetPlaying
            val remaining = when {
                !snippet -> 1f - (q.elapsedMs.toFloat() / q.windowMs).coerceIn(0f, 1f)
                answering -> smoothCountdown(q.answerLeftMs, q.answerTotalMs, running = !q.called, phase = true to q.extensions)
                else -> smoothCountdown(q.listenLeftMs, q.listenTotalMs, running = !q.called && !q.loading, phase = false to q.extensions)
            }
            val ringColor = if (answering) SNIPPET_ANSWER_COLOR else r.challenge.colors[0]
            val track = MaterialTheme.colorScheme.surfaceContainerHighest
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                drawArc(track, 0f, 360f, false, style = Stroke(stroke))
                drawArc(ringColor, -90f, 360f * remaining, false, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            val music = if (snippet) q.snippetPlaying else !q.called
            Pulse(active = music && !q.loading, color = ringColor)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (q.loading) CircularProgressIndicator()
                else if (r.challenge == Challenge.SLOWMO) {
                    Text("×%.2f".format(q.speed), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.quiz_speed), style = MaterialTheme.typography.labelMedium)
                } else if (snippet) {
                    val ms = if (answering) q.answerLeftMs else q.listenLeftMs
                    Text(
                        "${(ms.coerceAtLeast(0) + 999) / 1000}",
                        style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
                        color = if (answering) SNIPPET_ANSWER_COLOR else Color.Unspecified,
                    )
                    Text(
                        stringResource(if (answering) R.string.quiz_to_answer else R.string.quiz_music_left),
                        style = MaterialTheme.typography.labelMedium,
                    )
                } else {
                    val left = ((q.windowMs - q.elapsedMs).coerceAtLeast(0) + 999) / 1000
                    Text("$left", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.quiz_seconds), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }) {
        Spacer(Modifier.height(16.dp))
        // The snippet is short on purpose: say so when it stops, and how to hear more.
        val over = r.challenge == Challenge.SNIPPET && !q.loading && !q.called && !q.snippetPlaying
        androidx.compose.animation.AnimatedVisibility(over) {
            Text(
                stringResource(R.string.quiz_snippet_over),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Text(
            stringResource(R.string.quiz_worth, potential),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(24.dp))
        AnswerArea(vm, state, q, enabled = !q.loading) {
            if (r.challenge == Challenge.SNIPPET) {
                FilledTonalButton(onClick = vm::playMore, enabled = !q.loading && !q.snippetPlaying) {
                    Icon(Icons.Rounded.Replay, null, Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.quiz_play_more))
                }
            }
        }
    }
}

/**
 * The bottom of a title-and-artist question: "I know it!" (or a button per team in buzzer
 * games), extra actions and "give up"; once called, the way the answer is given.
 */
@Composable
private fun AnswerArea(
    vm: GameViewModel,
    state: GameState,
    q: QuestionUi,
    enabled: Boolean = true,
    extra: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    val accent = state.roundConfig.challenge.colors[0]
    if (q.called) {
        val buzzed = q.buzzed
        if (buzzed != null && state.roundConfig.answer == AnswerMode.JUDGE) BuzzedJudge(vm, state, q)
        else {
            if (buzzed != null) BuzzedHeadline(state, buzzed)
            CalledAnswer(vm, state, buzzed ?: state.team)
        }
        return
    }
    if (state.config.turnMode == TurnMode.BUZZER) {
        Text(stringResource(R.string.quiz_buzz_hint), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    } else {
        Button(
            onClick = vm::callAnswer,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(72.dp),
        ) { Text(stringResource(R.string.quiz_i_know), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        extra()
        OutlinedButton(onClick = vm::showAnswer, enabled = enabled) { Text(stringResource(R.string.quiz_give_up)) }
    }
}


@Composable
private fun BuzzedHeadline(state: GameState, buzzed: Int) {
    val team = state.config.teams[buzzed]
    Text(
        stringResource(R.string.quiz_buzz_answers, "${team.emoji} ${team.name}"),
        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(team.color), textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
}

/** Buzzer games: the team that pressed answers out loud; the judge peeks and decides. */
@Composable
private fun BuzzedJudge(vm: GameViewModel, state: GameState, q: QuestionUi) {
    BuzzedHeadline(state, q.buzzed ?: return)
    val view = LocalView.current
    // Hold to see the answer without showing it to everyone.
    var peek by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(onPress = { peek = true; tryAwaitRelease(); peek = false })
            },
    ) {
        Text(
            if (peek) "${answerTitle(state)} — ${state.song.artist.orEmpty()}" else stringResource(R.string.quiz_hold_to_peek),
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            modifier = Modifier.padding(18.dp).fillMaxWidth(),
        )
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { vm.buzzerVerdict(true) },  // the reveal buzzes
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34D399), contentColor = Color.Black),
            modifier = Modifier.weight(1f).height(56.dp),
        ) { Text(stringResource(R.string.quiz_correct), style = MaterialTheme.typography.titleMedium) }
        OutlinedButton(onClick = { view.buzz(Buzz.WRONG); vm.buzzerVerdict(false) }, modifier = Modifier.weight(1f).height(56.dp)) {
            Text(stringResource(R.string.quiz_wrong), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** What counts as the title: the album for covers. */
private fun answerTitle(state: GameState): String =
    if (state.roundConfig.challenge == Challenge.COVER) state.song.album.orEmpty() else state.song.title

@Composable
private fun titleLabel(state: GameState) =
    stringResource(if (state.roundConfig.challenge == Challenge.COVER) R.string.quiz_typed_album else R.string.quiz_typed_title)

/** After "I know it!": say it to the judge, or type it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalledAnswer(vm: GameViewModel, state: GameState, fixedTeam: Int?) {
    when (state.roundConfig.answer) {
        AnswerMode.JUDGE -> {
            Text(stringResource(R.string.quiz_say_it), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = vm::showAnswer, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(stringResource(R.string.quiz_show_answer), style = MaterialTheme.typography.titleMedium)
            }
        }
        AnswerMode.TYPED -> TypedForm(vm, state, fixedTeam)
        AnswerMode.VOICE -> VoiceAnswer(vm, state, fixedTeam)
    }
}

/** Everyone plays: who called it? */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhoAnswers(state: GameState, team: Int?, onPick: (Int) -> Unit) {
    Text(stringResource(R.string.quiz_who_answers), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        state.config.teams.forEachIndexed { i, t -> TeamChip(t, team == i) { onPick(i) } }
    }
}

/** Spoken answer: tap the microphone and say the title and the artist. */
@Composable
private fun VoiceAnswer(vm: GameViewModel, state: GameState, fixedTeam: Int?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val listener = remember { VoiceListener(context) }
    DisposableEffect(listener) { onDispose { listener.stop() } }
    var team by remember { mutableStateOf(fixedTeam) }
    var status by remember { mutableStateOf<VoiceListener.Event?>(null) }
    var typing by remember { mutableStateOf(!listener.available) }
    if (typing) {
        if (!listener.available) {
            Text(stringResource(R.string.quiz_voice_unavailable), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 12.dp))
        }
        TypedForm(vm, state, fixedTeam)
        return
    }
    fun listen() {
        listener.listen { e ->
            status = e
            if (e is VoiceListener.Event.Done) team?.let { vm.submitSpoken(it, e.hypotheses) }
        }
    }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) listen() else typing = true }
    if (fixedTeam == null) WhoAnswers(state, team) { team = it }
    val listening = status is VoiceListener.Event.Listening || status is VoiceListener.Event.Partial
    val pulse = rememberInfiniteTransition(label = "mic")
    val scale by pulse.animateFloat(1f, 1.12f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "micScale")
    FilledTonalIconButton(
        onClick = {
            if (listening) return@FilledTonalIconButton
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            if (granted) listen() else permission.launch(android.Manifest.permission.RECORD_AUDIO)
        },
        enabled = team != null,
        modifier = Modifier.size(112.dp).scale(if (listening) scale else 1f),
    ) { Icon(Icons.Rounded.Mic, stringResource(R.string.quiz_voice_tap), modifier = Modifier.size(56.dp)) }
    Text(
        when (val e = status) {
            null -> stringResource(R.string.quiz_voice_tap)
            VoiceListener.Event.Listening -> stringResource(R.string.quiz_voice_listening)
            is VoiceListener.Event.Partial -> "«${e.text}»"
            is VoiceListener.Event.Done -> "«${e.hypotheses.first()}»"
            is VoiceListener.Event.Failed ->
                if (VoiceListener.isLanguageMissing(e.code)) stringResource(R.string.quiz_voice_no_language, listener.languageName)
                else stringResource(R.string.quiz_voice_failed)
        },
        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 12.dp),
    )
    (status as? VoiceListener.Event.Failed)?.takeIf { VoiceListener.isLanguageMissing(it.code) }?.let {
        FilledTonalButton(onClick = {
            if (listener.downloadLanguage()) status = null else listener.openSettings()
        }) { Text(stringResource(R.string.quiz_voice_get_language, listener.languageName)) }
    }
    Row {
        TextButton(onClick = { listener.stop(); typing = true }) { Text(stringResource(R.string.quiz_voice_type_instead)) }
        TextButton(onClick = { listener.stop(); vm.showAnswer() }) { Text(stringResource(R.string.quiz_show_answer)) }
    }
}

@Composable
private fun TypedForm(vm: GameViewModel, state: GameState, fixedTeam: Int?) {
    var team by remember { mutableStateOf(fixedTeam) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    if (fixedTeam == null) WhoAnswers(state, team) { team = it }
    androidx.compose.material3.OutlinedTextField(
        value = title, onValueChange = { title = it }, singleLine = true,
        label = { Text(titleLabel(state)) },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
            imeAction = androidx.compose.ui.text.input.ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    androidx.compose.material3.OutlinedTextField(
        value = artist, onValueChange = { artist = it }, singleLine = true,
        label = { Text(stringResource(R.string.quiz_typed_artist)) },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
        ),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = { team?.let { vm.submitTyped(it, title, artist) } },
        enabled = team != null && (title.isNotBlank() || artist.isNotBlank()),
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) { Text(stringResource(R.string.quiz_check), style = MaterialTheme.typography.titleMedium) }
    TextButton(onClick = vm::showAnswer) { Text(stringResource(R.string.quiz_show_answer)) }
}

@Composable
private fun TeamChip(team: Team, on: Boolean, onClick: () -> Unit) {
    val color = Color(team.color)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (on) color else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (on) Color.Black else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, color),
    ) {
        Text(
            "${team.emoji} ${team.name}" + if (on) "  ✓" else "",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun LyricsQuestion(vm: GameViewModel, state: GameState, q: QuestionUi) {
    val potential = Scoring.points(Scoring.TITLE_POINTS, q.multiplier) + Scoring.points(Scoring.ARTIST_POINTS, q.multiplier)
    val accent = state.roundConfig.challenge.colors[0]
    SplitCard(visual = {
        Icon(Icons.Rounded.Lyrics, null, tint = accent, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        q.lyrics.take(q.shownLines).forEachIndexed { i, line ->
            // Each new verse fades in.
            var shown by remember(i) { mutableStateOf(false) }
            LaunchedEffect(i) { shown = true }
            val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(500), label = "verse")
            Text(
                line,
                style = MaterialTheme.typography.headlineSmall,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 6.dp).alpha(alpha),
            )
        }
    }) {
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.quiz_worth, potential),
            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(20.dp))
        AnswerArea(vm, state, q) {
            FilledTonalButton(onClick = vm::moreLines, enabled = q.shownLines < q.lyrics.size) {
                Text(stringResource(R.string.quiz_more_lines))
            }
        }
    }
}

@Composable
private fun CoverQuestion(vm: GameViewModel, state: GameState, q: QuestionUi) {
    val potential = Scoring.points(Scoring.TITLE_POINTS, q.multiplier) + Scoring.points(Scoring.ARTIST_POINTS, q.multiplier)
    val side = if (LocalWide.current) 240.dp else 260.dp
    SplitCard(visual = {
        PixelatedCover(state.song.coverArt, q.coverStep, Modifier.size(side).clip(RoundedCornerShape(20.dp)))
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.LinearProgressIndicator(
            progress = { 1f - (q.elapsedMs.toFloat() / q.windowMs).coerceIn(0f, 1f) },
            color = state.roundConfig.challenge.colors[0],
            modifier = Modifier.width(side),
        )
    }) {
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.quiz_cover_question), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.quiz_worth, potential),
            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(16.dp))
        AnswerArea(vm, state, q)
    }
}

/** The cover shrunk to a few pixels across and blown up again: blocky until the last step. */
@Composable
private fun PixelatedCover(coverArt: String?, step: Int, modifier: Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val url = org.arcania.ui.components.coverUrl(coverArt, 300)
    val bitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, url) {
        value = url?.let { loadBitmap(context, it) }
    }
    val pixels = Scoring.COVER_STEPS[step.coerceIn(0, Scoring.COVER_STEPS.lastIndex)]
    val shown = remember(bitmap, pixels) {
        bitmap?.let { b -> if (pixels == 0) b else android.graphics.Bitmap.createScaledBitmap(b, pixels, pixels, true) }?.asImageBitmap()
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (shown == null) CircularProgressIndicator()
        else androidx.compose.foundation.Image(
            shown, null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            filterQuality = if (pixels == 0) androidx.compose.ui.graphics.FilterQuality.Medium else androidx.compose.ui.graphics.FilterQuality.None,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private suspend fun loadBitmap(context: android.content.Context, url: String): android.graphics.Bitmap? {
    val request = coil3.request.ImageRequest.Builder(context)
        .data(url)
        .size(300)
        .allowHardware(false)
        .build()
    val result = coil3.SingletonImageLoader.get(context).execute(request)
    return (result as? coil3.request.SuccessResult)?.image?.toBitmap()
}

/** A card of a timeline: the year, big, and the song. */
/** Timeline: which slot is which, in words ("Between 1974 and 1990"). */
@Composable
private fun slotLabel(cards: List<org.arcania.data.api.Song>, slot: Int): String {
    val years = cards.map { it.year ?: 0 }
    return when {
        years.isEmpty() -> stringResource(R.string.quiz_here)
        slot == 0 -> stringResource(R.string.quiz_before, years.first())
        slot >= years.size -> stringResource(R.string.quiz_after, years.last())
        else -> stringResource(R.string.quiz_between, years[slot - 1], years[slot])
    }
}

@Composable
private fun TimelineQuestion(vm: GameViewModel, state: GameState, q: QuestionUi) {
    val team = state.team ?: return
    val t = state.config.teams[team]
    val color = Color(t.color)
    val cards = state.timelines[team]
    val wide = LocalWide.current
    @Composable fun clock() {
        // The music left to hear, then the time left to place the card.
        val answering = q.answerLeftMs >= 0
        val share = if (answering) q.answerLeftMs.toFloat() / q.answerTotalMs else q.listenLeftMs.toFloat() / q.listenTotalMs
        val ringColor = if (answering) Color(0xFFF87171) else state.roundConfig.challenge.colors[0]
        val track = MaterialTheme.colorScheme.surfaceContainerHighest
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (wide) 104.dp else 96.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 9.dp.toPx()
                    drawArc(track, 0f, 360f, false, style = Stroke(stroke))
                    drawArc(ringColor, -90f, 360f * share.coerceIn(0f, 1f), false, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (q.loading) CircularProgressIndicator(Modifier.size(28.dp))
                    else {
                        val ms = if (answering) q.answerLeftMs else q.listenLeftMs
                        Text("${(ms + 999) / 1000}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(if (answering) R.string.quiz_to_answer else R.string.quiz_music_left),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            Spacer(Modifier.width(16.dp))
            // Pause keeps the music left; once it is over it cannot be played again.
            FilledTonalIconButton(
                onClick = vm::togglePlayback,
                enabled = !q.loading && !answering && !q.stealing,
                modifier = Modifier.size(56.dp),
            ) { Icon(if (q.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null) }
        }
    }
    @Composable fun actions() {
        if (q.stealing) { StealPanel(vm, state, q); return }
        Button(onClick = vm::placeCard, enabled = q.slot != null, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(stringResource(R.string.quiz_confirm), style = MaterialTheme.typography.titleMedium)
        }
        TextButton(onClick = vm::replaceSong, enabled = !q.stealing) { Text(stringResource(R.string.quiz_other_song)) }
    }
    @Composable fun slots() {
        // Older at the top, newer at the bottom, and every gap says which years it sits between.
        TimeEdge(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.quiz_older))
        for (slot in 0..cards.size) {
            val selected = q.slot == slot
            Surface(
                onClick = { vm.pickSlot(slot) },
                enabled = !q.stealing,
                shape = CircleShape,
                color = if (selected) color else Color.Transparent,
                contentColor = if (selected) Color.Black else color,
                border = BorderStroke(if (selected) 2.dp else 1.dp, color),
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                Text(
                    (if (selected) "✓ " else "") + slotLabel(cards, slot),
                    style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else null,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            cards.getOrNull(slot)?.let { TimelineCard(it, color) }
        }
        TimeEdge(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.quiz_newer))
    }
    @Composable fun heading() {
        Text("${t.emoji} " + stringResource(R.string.quiz_place_it), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        if (!q.stealing) clock()
    }
    if (wide) {
        // As in the answer: controls on the left third, the timeline across the other two.
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                heading()
                Spacer(Modifier.height(16.dp))
                actions()
            }
            Box(Modifier.weight(2f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                TimelineSlotStrip(cards, color, q.slot, enabled = !q.stealing, onPick = vm::pickSlot)
            }
        }
    } else {
        CardColumn {
            heading()
            slots()
            Spacer(Modifier.height(16.dp))
            actions()
        }
    }
}

/** Where to put the card, left (older) to right (newer): a gap to tap between every two cards. */
@Composable
private fun TimelineSlotStrip(cards: List<org.arcania.data.api.Song>, color: Color, selected: Int?, enabled: Boolean, onPick: (Int) -> Unit) {
    TimelineEnds {
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(cards.size * 2 + 1) { i ->
                if (i % 2 == 1) TimelineTile(cards[i / 2], color, highlight = null)
                else {
                    val slot = i / 2
                    val on = selected == slot
                    Surface(
                        onClick = { onPick(slot) },
                        enabled = enabled,
                        shape = RoundedCornerShape(16.dp),
                        color = if (on) color else Color.Transparent,
                        contentColor = if (on) Color.Black else color,
                        border = BorderStroke(if (on) 3.dp else 1.5.dp, color),
                        modifier = Modifier.width(if (on) 132.dp else 76.dp).height(if (on) 168.dp else 148.dp),
                    ) {
                        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(if (on) "?" else "+", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black)
                            Text(
                                slotLabel(cards, slot), style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (on) FontWeight.Bold else null, textAlign = TextAlign.Center, maxLines = 3,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "Older" on the left and "newer" on the right, above a horizontal timeline. */
@Composable
private fun TimelineEnds(content: @Composable () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.quiz_older).uppercase(), style = MaterialTheme.typography.labelLarge, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.quiz_newer).uppercase(), style = MaterialTheme.typography.labelLarge, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 4.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** "Older" / "newer" at the ends of a timeline. */
@Composable
private fun TimeEdge(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 2.sp)
    }
}

/** Timeline: the card is placed; the other teams may spend a steal before the answer is shown. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StealPanel(vm: GameViewModel, state: GameState, q: QuestionUi) {
    Text(stringResource(R.string.quiz_steal_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.padding(vertical = 8.dp)) {
        state.config.teams.forEachIndexed { i, t ->
            if (i == state.team) return@forEachIndexed
            val stealing = i in q.stealers
            val left = state.steals.getOrElse(i) { 0 }
            if (!stealing && left == 0) return@forEachIndexed
            TeamChip(t.copy(name = t.name + " · " + stringResource(R.string.quiz_steals_left, left)), stealing) { vm.steal(i) }
        }
    }
    Button(onClick = vm::revealTimeline, modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Text(stringResource(R.string.quiz_reveal), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun TimelineCard(song: org.arcania.data.api.Song, color: Color, highlight: Color? = null) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = highlight?.copy(alpha = 0.25f) ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(if (highlight != null) 2.dp else 1.dp, highlight ?: color.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${song.year ?: "?"}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = color, modifier = Modifier.width(72.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}


/**
 * Timeline answer: the song, the verdict and the buttons first, so "next" is always at hand;
 * then the team's timeline with the card where it was put. Side by side when the screen is
 * wide, with the timeline running left to right across two thirds of it.
 */
@Composable
private fun TimelineReveal(vm: GameViewModel, state: GameState, phase: Phase.Reveal) {
    val team = state.team ?: return
    val color = Color(state.config.teams[team].color)
    var bonus by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    // Steals: what each stealing team got right (0 title, 1 artist, 2 year).
    val correct = remember { androidx.compose.runtime.mutableStateMapOf<Int, Set<Int>>() }
    val good = Color(0xFF34D399)
    val bad = Color(0xFFF87171)
    val mark = if (phase.fits) good else bad
    val wide = LocalWide.current

    @Composable fun verdict() {
        Text(
            when {
                phase.fits -> stringResource(R.string.quiz_fits)
                phase.slot == null -> stringResource(R.string.quiz_time_up)
                else -> stringResource(R.string.quiz_does_not_fit)
            },
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = mark,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
        )
        if (phase.fits) {
            val t = state.config.teams[team]
            Spacer(Modifier.height(8.dp))
            TeamChip(t.copy(name = stringResource(R.string.quiz_bonus, Scoring.TIMELINE_BONUS)), bonus) { bonus = !bonus }
        }
        if (phase.stealers.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            if (phase.fits) {
                Text(stringResource(R.string.quiz_steal_lost), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            } else StealJudging(state, phase.stealers, correct)
        }
        Spacer(Modifier.height(16.dp))
        NextRow(playing, onToggle = { playing = !playing; vm.togglePlayback() }) {
            vm.awardTimeline(bonus, phase.stealers.associateWith { correct[it].orEmpty().size })
        }
        ExcludeButton(vm, dated = true)
    }

    if (wide) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SongReveal(state, coverSize = 110.dp)
                verdict()
            }
            Box(Modifier.weight(2f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                TimelineStrip(state, team, phase.slot, color, mark)
            }
        }
    } else {
        CardColumn {
            SongReveal(state)
            verdict()
            Spacer(Modifier.height(20.dp))
            TimeEdge(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.quiz_older))
            val cards = state.timelines[team]
            val slot = phase.slot ?: -1
            if (slot < 0) TimelineCard(state.song, color, highlight = mark)
            cards.forEachIndexed { i, card ->
                if (i == slot) TimelineCard(state.song, color, highlight = mark)
                Spacer(Modifier.height(6.dp))
                TimelineCard(card, color)
            }
            if (slot >= cards.size) { Spacer(Modifier.height(6.dp)); TimelineCard(state.song, color, highlight = mark) }
            TimeEdge(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.quiz_newer))
        }
    }
}

/** The stealing teams, each with what they got right, and who takes the card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StealJudging(state: GameState, stealers: List<Int>, correct: MutableMap<Int, Set<Int>>) {
    Text(stringResource(R.string.quiz_steal_judge), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    val parts = listOf(R.string.quiz_typed_title, R.string.quiz_typed_artist, R.string.quiz_year_short)
    stealers.forEach { i ->
        val st = state.config.teams[i]
        FlowRow(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(st.emoji, fontSize = 22.sp, modifier = Modifier.align(Alignment.CenterVertically))
            parts.forEachIndexed { k, label ->
                val on = k in correct[i].orEmpty()
                androidx.compose.material3.FilterChip(
                    selected = on,
                    onClick = { correct[i] = correct[i].orEmpty().let { if (on) it - k else it + k } },
                    label = { Text(stringResource(label)) },
                )
            }
        }
    }
    val winner = Scoring.stealWinner(stealers.associateWith { correct[it].orEmpty().size })
    Text(
        winner?.let { stringResource(R.string.quiz_steal_winner, state.config.teams[it].let { w -> "${w.emoji} ${w.name}" }) }
            ?: stringResource(R.string.quiz_steal_nobody),
        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        color = winner?.let { Color(state.config.teams[it].color) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** The team's timeline left (older) to right (newer), scrolled to where the new card went. */
@Composable
private fun TimelineStrip(state: GameState, team: Int, slot: Int?, color: Color, mark: Color) {
    val cards = state.timelines[team]
    // The new card's place in the row: before everything when time ran out.
    val at = (slot ?: -1).coerceIn(-1, cards.size).let { if (it < 0) 0 else it }
    val row: List<Pair<org.arcania.data.api.Song, Boolean>> =
        cards.map { it to false }.toMutableList().apply { add(at, state.song to true) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(Unit) { list.animateScrollToItem((at - 1).coerceAtLeast(0)) }
    TimelineEnds {
        androidx.compose.foundation.lazy.LazyRow(
            state = list,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(row.size) { i ->
                val (song, isNew) = row[i]
                TimelineTile(song, color, highlight = if (isNew) mark else null)
            }
        }
    }
}

/** One card of the horizontal timeline: the year big, the title and the artist under it. */
@Composable
private fun TimelineTile(song: org.arcania.data.api.Song, color: Color, highlight: Color?) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = highlight?.copy(alpha = 0.25f) ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(if (highlight != null) 3.dp else 1.dp, highlight ?: color.copy(alpha = 0.6f)),
        modifier = Modifier.width(132.dp).height(if (highlight != null) 168.dp else 148.dp),
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("${song.year ?: "?"}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = highlight ?: color)
            Spacer(Modifier.height(6.dp))
            Text(song.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(song.artist.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

/** For a song with a wrong year, or one that should not come up again. */
@Composable
private fun ExcludeButton(vm: GameViewModel, dated: Boolean) {
    TextButton(onClick = vm::excludeSong, modifier = Modifier.padding(top = 8.dp)) {
        Icon(Icons.Rounded.Block, null, Modifier.padding(end = 6.dp).size(18.dp))
        Text(stringResource(if (dated) R.string.quiz_exclude_year else R.string.quiz_exclude))
    }
}

@Composable
private fun Pulse(active: Boolean, color: Color) {
    val t = rememberInfiniteTransition(label = "pulse")
    val scale by t.animateFloat(0.55f, 0.75f, infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    Box(
        Modifier
            .fillMaxSize()
            .scale(if (active) scale else 0.55f)
            .clip(CircleShape)
            .background(color.copy(alpha = if (active) 0.25f else 0.1f))
    )
}

@Composable
private fun YearQuestion(vm: GameViewModel, state: GameState, q: QuestionUi) {
    val team = state.answering.firstOrNull { it !in q.yearGuesses } ?: return
    // A fresh entry for each team that guesses.
    key(team) { YearEntry(vm, state, q, team) }
}

/**
 * One team's year guess: the question and what has been entered on one side, big buttons on
 * the other (side by side when the screen is wide, stacked when it is tall).
 */
@Composable
private fun YearEntry(vm: GameViewModel, state: GameState, q: QuestionUi, team: Int) {
    val t = state.config.teams[team]
    val actual = state.song.year ?: 2000
    val mode = state.roundConfig.yearMode
    val now = Calendar.getInstance().get(Calendar.YEAR)
    val decade = actual / 10 * 10
    val accent = state.roundConfig.challenge.colors[0]
    // Decade hint: the last digit; free: up to four digits.
    var digits by remember { mutableStateOf("") }
    val year = when (mode) {
        YearMode.DECADE_HINT -> digits.toIntOrNull()?.let { decade + it }
        YearMode.FREE -> digits.takeIf { it.length == 4 }?.toInt()
        YearMode.CHOICES -> null
    }
    val valid = year != null && year in 1900..now
    var paused by remember { mutableStateOf(false) }
    val wide = LocalWide.current

    @Composable fun info() {
        Text(t.emoji, fontSize = if (wide) 44.sp else 56.sp)
        Text(
            if (state.team == null) stringResource(R.string.quiz_turn_of, t.name) else stringResource(R.string.quiz_which_year),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(t.color), textAlign = TextAlign.Center,
        )
        if (q.loading) CircularProgressIndicator(Modifier.padding(12.dp))
        if (mode != YearMode.CHOICES) {
            Spacer(Modifier.height(12.dp))
            // The year as it is being typed: known digits solid, missing ones as gaps.
            val shown = when (mode) {
                YearMode.DECADE_HINT -> "${decade / 10}" + (digits.ifEmpty { "_" })
                else -> digits.padEnd(4, '_')
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEachIndexed { i, c ->
                    val hint = mode == YearMode.DECADE_HINT && i < 3
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (c == '_') MaterialTheme.colorScheme.surfaceContainerHigh else if (hint) accent.copy(alpha = 0.25f) else accent.copy(alpha = 0.55f),
                        modifier = Modifier.size(width = 60.dp, height = 80.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(if (c == '_') "" else "$c", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
            if (year != null && !valid) {
                Text(stringResource(R.string.quiz_year_invalid, now), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (state.answering.size > 1) {
            Text(
                stringResource(R.string.quiz_guesses_progress, q.yearGuesses.size, state.answering.size),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { paused = !paused; vm.togglePlayback() }) {
                Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null)
            }
            TextButton(onClick = vm::replaceSong) { Text(stringResource(R.string.quiz_other_song)) }
        }
    }

    @Composable fun buttons(fill: Boolean) {
        when (mode) {
            YearMode.CHOICES -> YearChoices(q.yearChoices, fill) { vm.guessYear(team, it) }
            else -> YearKeypad(
                fill = fill,
                digitEnabled = { d ->
                    if (mode == YearMode.DECADE_HINT) decade + d <= now
                    else digits.length < 4
                },
                deleteEnabled = digits.isNotEmpty(),
                okEnabled = valid,
                onDigit = { d -> digits = if (mode == YearMode.DECADE_HINT) "$d" else digits + d },
                onDelete = { digits = digits.dropLast(1) },
                onOk = { year?.let { vm.guessYear(team, it) } },
            )
        }
    }

    if (wide) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { info() }
            Column(Modifier.weight(1f).fillMaxHeight()) { buttons(fill = true) }
        }
    } else {
        CardColumn {
            info()
            Spacer(Modifier.height(16.dp))
            buttons(fill = false)
        }
    }
}

/** The year options, big and well apart so nobody taps the wrong one. */
@Composable
private fun YearChoices(choices: List<Int>, fill: Boolean, onPick: (Int) -> Unit) {
    Column(
        if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        choices.chunked(2).forEach { row ->
            Row(
                (if (fill) Modifier.weight(1f) else Modifier.height(96.dp)).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                row.forEach { y ->
                    FilledTonalButton(
                        onClick = { onPick(y) },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) { Text("$y", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/** A phone-style keypad: 1–9, then delete, 0 and OK. With [fill] it takes all the height it is given. */
@Composable
private fun YearKeypad(
    fill: Boolean,
    digitEnabled: (Int) -> Boolean,
    deleteEnabled: Boolean,
    okEnabled: Boolean,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onOk: () -> Unit,
) {
    val view = LocalView.current
    val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(DELETE_KEY, 0, OK_KEY))
    Column(
        if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rows.forEach { row ->
            Row(
                (if (fill) Modifier.weight(1f) else Modifier.height(68.dp)).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { key ->
                    val m = Modifier.weight(1f).fillMaxHeight()
                    val shape = RoundedCornerShape(18.dp)
                    when (key) {
                        DELETE_KEY -> FilledTonalButton(onClick = onDelete, enabled = deleteEnabled, shape = shape, modifier = m) {
                            Icon(Icons.AutoMirrored.Rounded.Backspace, stringResource(R.string.quiz_delete_digit))
                        }
                        OK_KEY -> Button(onClick = { view.buzz(Buzz.PRESS); onOk() }, enabled = okEnabled, shape = shape, modifier = m) {
                            Icon(Icons.Rounded.Check, stringResource(R.string.quiz_confirm))
                        }
                        else -> FilledTonalButton(
                            onClick = { onDigit(key) },
                            enabled = digitEnabled(key),
                            shape = shape,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            modifier = m,
                        ) { Text("$key", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

private const val DELETE_KEY = -1
private const val OK_KEY = -2

@Composable
private fun SongReveal(state: GameState, coverSize: androidx.compose.ui.unit.Dp? = null) {
    val song = state.song
    val cover = state.roundConfig.challenge == Challenge.COVER
    CoverArt(song.coverArt, Modifier.size(coverSize ?: if (LocalWide.current) 170.dp else 200.dp), shape = RoundedCornerShape(20.dp))
    Text(
        if (cover) song.album.orEmpty() else song.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp),
    )
    Text(song.artist.orEmpty(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
    Text(
        listOfNotNull(if (cover) song.title else song.album, song.year?.toString()).joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RevealCard(vm: GameViewModel, state: GameState, phase: Phase.Reveal) {
    if (state.roundConfig.challenge == Challenge.TIMELINE) { TimelineReveal(vm, state, phase); return }
    var playing by remember { mutableStateOf(true) }
    SplitCard(visual = { SongReveal(state) }) {
        Spacer(Modifier.height(16.dp))
        if (state.roundConfig.challenge == Challenge.YEAR) {
            val actual = state.song.year ?: 0
            val awards = phase.yearGuesses.mapValues { (_, g) -> Scoring.yearPoints(state.roundConfig.yearMode, g, actual) }
            phase.yearGuesses.forEach { (team, guess) ->
                val t = state.config.teams[team]
                val pts = awards[team] ?: 0
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.emoji, fontSize = 22.sp)
                    Text(t.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                    Text("$guess", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (pts > 0) "+$pts" else "0",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (pts > 0) Color(t.color) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(56.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            NextRow(playing, onToggle = { playing = !playing; vm.togglePlayback() }) { vm.award(awards) }
        } else {
            val title = Scoring.points(Scoring.TITLE_POINTS, phase.multiplier)
            val artist = Scoring.points(Scoring.ARTIST_POINTS, phase.multiplier)
            // Who got each part: by default the team whose turn it is; any team can take
            // it (a rebound) and nobody is also an option.
            val typed = phase.typed
            var titleTeam by remember { mutableStateOf(typed?.team?.takeIf { typed.titleOk } ?: phase.buzzer) }
            var artistTeam by remember { mutableStateOf(typed?.team?.takeIf { typed.artistOk } ?: phase.buzzer) }
            if (typed != null) TypedResult(state, typed)
            Text(
                stringResource(R.string.quiz_who_got_it),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
            AwardRow(
                stringResource(if (state.roundConfig.challenge == Challenge.COVER) R.string.quiz_album_pts else R.string.quiz_title_pts, title),
                state, titleTeam,
            ) { titleTeam = it }
            AwardRow(stringResource(R.string.quiz_artist_pts, artist), state, artistTeam) { artistTeam = it }
            Spacer(Modifier.height(16.dp))
            NextRow(playing, onToggle = { playing = !playing; vm.togglePlayback() }) {
                val awards = mutableMapOf<Int, Int>()
                titleTeam?.let { awards.merge(it, title, Int::plus) }
                artistTeam?.let { awards.merge(it, artist, Int::plus) }
                vm.award(awards)
            }
        }
        ExcludeButton(vm, dated = state.roundConfig.challenge == Challenge.YEAR)
    }
}

/** What the team typed, marked right or wrong. */
@Composable
private fun TypedResult(state: GameState, typed: TypedAnswer) {
    val t = state.config.teams[typed.team]
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text("${t.emoji} ${t.name}", style = MaterialTheme.typography.labelLarge, color = Color(t.color))
            @Composable fun line(label: String, value: String, ok: Boolean) {
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (ok) "✓" else "✗", color = if (ok) Color(0xFF34D399) else Color(0xFFF87171), fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                    Text("$label: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (typed.heard == null) Text(value.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (typed.heard != null) {
                Text(stringResource(R.string.quiz_heard, typed.heard), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                line(titleLabel(state), "", typed.titleOk)
                line(stringResource(R.string.quiz_typed_artist), "", typed.artistOk)
            } else {
                line(titleLabel(state), typed.title, typed.titleOk)
                line(stringResource(R.string.quiz_typed_artist), typed.artist, typed.artistOk)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AwardRow(label: String, state: GameState, selected: Int?, onSelect: (Int?) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // The team whose turn it is goes first.
        val order = state.team?.let { t -> listOf(t) + state.config.teams.indices.filter { it != t } } ?: state.config.teams.indices.toList()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            order.forEach { i ->
                val team = state.config.teams[i]
                val on = selected == i
                val color = Color(team.color)
                Surface(
                    onClick = { onSelect(if (on) null else i) },
                    shape = CircleShape,
                    color = if (on) color else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (on) Color.Black else MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, color),
                ) {
                    Text(
                        "${team.emoji} ${team.name}" + if (on) "  ✓" else "",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NextRow(playing: Boolean, onToggle: () -> Unit, onNext: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = onToggle, modifier = Modifier.size(56.dp)) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
        }
        Spacer(Modifier.width(12.dp))
        Button(onClick = onNext, modifier = Modifier.weight(1f).height(56.dp)) {
            Text(stringResource(R.string.quiz_next), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Standings(state: GameState) {
    val best = state.scores.maxOrNull()?.coerceAtLeast(1) ?: 1
    Column {
        state.standings.forEachIndexed { place, i ->
            val team = state.config.teams[i]
            var shown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { shown = true }
            val share by animateFloatAsState(if (shown) state.scores[i].toFloat() / best else 0f, tween(900, delayMillis = 120 * place), label = "bar")
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                // Tied teams share their place.
                val rank = state.scores.count { it > state.scores[i] } + 1
                Text("$rank", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(24.dp))
                Text(team.emoji, fontSize = 24.sp)
                Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(36.dp)) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(share.coerceAtLeast(0.02f))
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(team.color).copy(alpha = 0.8f))
                    )
                    Text(
                        team.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp),
                    )
                }
                Text("${state.scores[i]}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 40.dp), textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun GameOver(state: GameState, onAgain: () -> Unit, onExit: () -> Unit) {
    val top = state.scores.maxOrNull() ?: 0
    val winners = state.config.teams.indices.filter { state.scores[it] == top }
    SplitCard(visual = {
        Icon(Icons.Rounded.EmojiEvents, null, tint = Color(0xFFFFC83D), modifier = Modifier.size(64.dp))
        val names = winners.joinToString(" & ") { state.config.teams[it].let { t -> "${t.emoji} ${t.name}" } }
        Text(
            if (winners.size > 1) stringResource(R.string.quiz_tie, names) else stringResource(R.string.quiz_winner, names),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Spacer(Modifier.height(12.dp))
        if (state.config.teams.size > 1) {
            Podium(state)
            Spacer(Modifier.height(20.dp))
        }
    }) {
        Standings(state)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAgain, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(stringResource(R.string.quiz_play_again), style = MaterialTheme.typography.titleMedium)
        }
        TextButton(onClick = onExit, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.quiz_back_to_setup)) }
    }
}
