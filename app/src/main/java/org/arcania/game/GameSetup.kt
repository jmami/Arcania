package org.arcania.game

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.arcania.R
import org.arcania.ui.common.LocalNavActions

/*
 * Music quiz: the setup screen (teams, where the songs come from, the rounds).
 */

val Challenge.icon: ImageVector
    get() = when (this) {
        Challenge.SNIPPET -> Icons.Rounded.GraphicEq
        Challenge.SLOWMO -> Icons.Rounded.SlowMotionVideo
        Challenge.YEAR -> Icons.Rounded.Event
    }

val Challenge.colors: List<Color>
    get() = when (this) {
        Challenge.SNIPPET -> listOf(Color(0xFF7C5CFF), Color(0xFF3A1FB8))
        Challenge.SLOWMO -> listOf(Color(0xFF14B8A6), Color(0xFF0E5E73))
        Challenge.YEAR -> listOf(Color(0xFFF59E0B), Color(0xFFB45309))
    }

@Composable
fun Challenge.label(): String = stringResource(
    when (this) {
        Challenge.SNIPPET -> R.string.quiz_snippet
        Challenge.SLOWMO -> R.string.quiz_slowmo
        Challenge.YEAR -> R.string.quiz_year
    }
)

@Composable
fun Challenge.rules(): String = stringResource(
    when (this) {
        Challenge.SNIPPET -> R.string.quiz_snippet_rules
        Challenge.SLOWMO -> R.string.quiz_slowmo_rules
        Challenge.YEAR -> R.string.quiz_year_rules
    }
)

@Composable
fun Difficulty.label(): String = stringResource(
    when (this) {
        Difficulty.EASY -> R.string.quiz_easy
        Difficulty.NORMAL -> R.string.quiz_normal
        Difficulty.HARD -> R.string.quiz_hard
        Difficulty.EXPERT -> R.string.quiz_expert
    }
)

@Composable
fun SnippetPosition.label(): String = stringResource(
    when (this) {
        SnippetPosition.START -> R.string.quiz_pos_start
        SnippetPosition.MIDDLE -> R.string.quiz_pos_middle
        SnippetPosition.END -> R.string.quiz_pos_end
        SnippetPosition.RANDOM -> R.string.quiz_pos_random
    }
)

@Composable
fun YearMode.label(): String = stringResource(
    when (this) {
        YearMode.CHOICES -> R.string.quiz_year_choices
        YearMode.DECADE_HINT -> R.string.quiz_year_decade
        YearMode.FREE -> R.string.quiz_year_free
    }
)

/** One line describing a round's settings. */
@Composable
fun RoundConfig.summary(turnMode: TurnMode): String {
    val count = pluralStringResource(
        if (turnMode == TurnMode.TURNS) R.plurals.quiz_songs_per_team else R.plurals.quiz_songs, songs, songs,
    )
    val detail = when (challenge) {
        Challenge.SNIPPET -> "${position.label()} · ${difficulty.label()}"
        Challenge.SLOWMO -> difficulty.label() + if (tape) " · " + stringResource(R.string.quiz_tape_short) else ""
        Challenge.YEAR -> yearMode.label()
    }
    return "$detail · $count"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameSetupScreen(vm: GameViewModel, contentPadding: PaddingValues) {
    val nav = LocalNavActions.current
    val config by vm.config.collectAsState()
    val folders by vm.folders.collectAsState()
    val decades by vm.decades.collectAsState()
    val genres by vm.genres.collectAsState()
    val poolSize by vm.poolSize.collectAsState()
    val starting by vm.starting.collectAsState()
    var editing by remember { mutableStateOf<Int?>(null) }
    var allGenres by remember { mutableStateOf(false) }
    val need = config.totalSongs

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                Text(stringResource(R.string.quiz_title), style = MaterialTheme.typography.headlineMedium)
            }
            Text(
                stringResource(R.string.quiz_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            // ---- teams
            Section(stringResource(R.string.quiz_teams))
            config.teams.forEachIndexed { i, team ->
                TeamRow(
                    team,
                    canRemove = config.teams.size > 1,
                    onChange = { vm.updateTeam(i, it) },
                    onRemove = { vm.removeTeam(i) },
                )
            }
            if (config.teams.size < TEAM_COLORS.size) {
                TextButton(onClick = vm::addTeam, modifier = Modifier.padding(start = 12.dp)) {
                    Icon(Icons.Rounded.Add, null, Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.quiz_add_team))
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                TurnMode.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = config.turnMode == mode,
                        onClick = { vm.updateConfig { it.copy(turnMode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(i, TurnMode.entries.size),
                    ) {
                        Text(stringResource(if (mode == TurnMode.TURNS) R.string.quiz_mode_turns else R.string.quiz_mode_open))
                    }
                }
            }
            Hint(stringResource(if (config.turnMode == TurnMode.TURNS) R.string.quiz_mode_turns_desc else R.string.quiz_mode_open_desc))

            // ---- songs
            Section(stringResource(R.string.quiz_songs_source))
            val f = config.filter
            if (folders.size > 1) {
                SubLabel(stringResource(R.string.libraries))
                Chips {
                    FilterChip(selected = f.folders.isEmpty(), onClick = { vm.updateFilter { it.copy(folders = emptySet()) } }, label = { Text(stringResource(R.string.quiz_all)) })
                    folders.forEach { folder ->
                        FilterChip(
                            selected = folder.id in f.folders,
                            onClick = { vm.updateFilter { it.copy(folders = it.folders.toggle(folder.id)) } },
                            label = { Text(folder.name) },
                        )
                    }
                }
            }
            if (decades.isNotEmpty()) {
                SubLabel(stringResource(R.string.quiz_decades))
                Chips {
                    FilterChip(selected = f.decades.isEmpty(), onClick = { vm.updateFilter { it.copy(decades = emptySet()) } }, label = { Text(stringResource(R.string.quiz_all)) })
                    decades.forEach { d ->
                        FilterChip(
                            selected = d.decade in f.decades,
                            onClick = { vm.updateFilter { it.copy(decades = it.decades.toggle(d.decade)) } },
                            label = { Text(decadeLabel(d.decade)) },
                        )
                    }
                }
            }
            if (genres.isNotEmpty()) {
                SubLabel(stringResource(R.string.quiz_genres))
                Chips {
                    FilterChip(selected = f.genres.isEmpty(), onClick = { vm.updateFilter { it.copy(genres = emptySet()) } }, label = { Text(stringResource(R.string.quiz_all)) })
                    // Selected genres always show, even past the first few.
                    val shown = if (allGenres) genres else genres.take(10) + genres.drop(10).filter { it.genre in f.genres }
                    shown.forEach { g ->
                        FilterChip(
                            selected = g.genre in f.genres,
                            onClick = { vm.updateFilter { it.copy(genres = it.genres.toggle(g.genre)) } },
                            label = { Text(g.genre) },
                        )
                    }
                    if (genres.size > 10) {
                        TextButton(onClick = { allGenres = !allGenres }) {
                            Text(stringResource(if (allGenres) R.string.quiz_less else R.string.quiz_more))
                        }
                    }
                }
            }
            SwitchRow(stringResource(R.string.quiz_starred_only), null, f.starredOnly) { v -> vm.updateFilter { it.copy(starredOnly = v) } }
            SwitchRow(stringResource(R.string.quiz_known_first), stringResource(R.string.quiz_known_first_desc), f.knownFirst) { v -> vm.updateFilter { it.copy(knownFirst = v) } }
            Text(
                poolSize?.let { pluralStringResource(R.plurals.quiz_pool, it, it) } ?: "…",
                style = MaterialTheme.typography.labelLarge,
                color = if ((poolSize ?: need) < need) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )

            // ---- rounds
            Section(stringResource(R.string.quiz_rounds))
            Chips {
                AssistChip(onClick = { vm.updateConfig { it.copy(rounds = Presets.QUICK) } }, label = { Text(stringResource(R.string.quiz_preset_quick)) })
                AssistChip(onClick = { vm.updateConfig { it.copy(rounds = Presets.CLASSIC) } }, label = { Text(stringResource(R.string.quiz_preset_classic)) })
                AssistChip(onClick = { vm.updateConfig { it.copy(rounds = Presets.EXPERT) } }, label = { Text(stringResource(R.string.quiz_preset_expert)) })
            }
            config.rounds.forEachIndexed { i, round ->
                RoundCard(
                    index = i,
                    round = round,
                    turnMode = config.turnMode,
                    isFirst = i == 0,
                    isLast = i == config.rounds.lastIndex,
                    onClick = { editing = i },
                    onMove = { to -> vm.moveRound(i, to) },
                    onRemove = { vm.removeRound(i) },
                )
            }
            TextButton(
                onClick = {
                    vm.addRound(RoundConfig(Challenge.SNIPPET))
                    editing = config.rounds.size
                },
                modifier = Modifier.padding(start = 12.dp),
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.quiz_add_round))
            }
        }

        // ---- start
        Surface(tonalElevation = 3.dp) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = contentPadding.calculateBottomPadding())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(pluralStringResource(R.plurals.quiz_rounds_count, config.rounds.size, config.rounds.size), style = MaterialTheme.typography.titleSmall)
                    Text(
                        pluralStringResource(R.plurals.quiz_songs, need, need),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = vm::start,
                    enabled = !starting && config.rounds.isNotEmpty() && (poolSize ?: 0) >= need,
                ) {
                    if (starting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.SportsEsports, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.quiz_play))
                }
            }
        }
    }

    editing?.let { i ->
        val round = config.rounds.getOrNull(i)
        if (round == null) editing = null
        else RoundEditor(round, config.turnMode, onChange = { vm.updateRound(i, it) }, onDismiss = { editing = null })
    }
}

fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

/** "80s" for 1980, "2010s" for 2010. */
fun decadeLabel(decade: Int): String =
    if (decade in 1900..1999) "${decade % 100}s" else "${decade}s"

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SubLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) { content() }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun TeamRow(team: Team, canRemove: Boolean, onChange: (Team) -> Unit, onRemove: () -> Unit) {
    val color = Color(team.color)
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Tap the badge for another animal; the dot cycles the colour.
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.25f))
                .border(2.dp, color, CircleShape)
                .clickable { onChange(team.copy(emoji = TEAM_EMOJIS.next(team.emoji))) },
            contentAlignment = Alignment.Center,
        ) { Text(team.emoji, fontSize = 24.sp) }
        Spacer(Modifier.width(12.dp))
        OutlinedTextField(
            value = team.name,
            onValueChange = { onChange(team.copy(name = it.take(24))) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(color)
                .clickable { onChange(team.copy(color = TEAM_COLORS.next(team.color))) }
        )
        IconButton(onClick = onRemove, enabled = canRemove) { Icon(Icons.Rounded.Close, stringResource(R.string.quiz_remove)) }
    }
}

private fun <T> List<T>.next(current: T): T = this[(indexOf(current) + 1).mod(size)]

@Composable
private fun RoundCard(
    index: Int,
    round: RoundConfig,
    turnMode: TurnMode,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(round.challenge.colors)),
                contentAlignment = Alignment.Center,
            ) { Icon(round.challenge.icon, null, tint = Color.White) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("${index + 1}. ${round.challenge.label()}", style = MaterialTheme.typography.titleSmall)
                Text(
                    round.summary(turnMode),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Column {
                IconButton(onClick = { onMove(index - 1) }, enabled = !isFirst, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.KeyboardArrowUp, null) }
                IconButton(onClick = { onMove(index + 1) }, enabled = !isLast, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.KeyboardArrowDown, null) }
            }
            IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, stringResource(R.string.quiz_remove)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RoundEditor(round: RoundConfig, turnMode: TurnMode, onChange: (RoundConfig) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Challenge.entries.forEach { c ->
                    val selected = c == round.challenge
                    Surface(
                        onClick = { onChange(round.copy(challenge = c)) },
                        shape = MaterialTheme.shapes.large,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(c.colors)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(c.icon, null, tint = Color.White) }
                            Text(c.label(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
            Text(
                round.challenge.rules(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )

            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (turnMode == TurnMode.TURNS) R.string.quiz_songs_per_team_label else R.string.quiz_songs_label),
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                )
                FilledTonalIconButton(onClick = { onChange(round.copy(songs = (round.songs - 1).coerceAtLeast(1))) }) { Icon(Icons.Rounded.Remove, null) }
                Text("${round.songs}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 12.dp))
                FilledTonalIconButton(onClick = { onChange(round.copy(songs = (round.songs + 1).coerceAtMost(20))) }) { Icon(Icons.Rounded.Add, null) }
            }

            if (round.challenge != Challenge.YEAR) {
                EditorLabel(stringResource(R.string.quiz_difficulty))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Difficulty.entries.forEachIndexed { i, d ->
                        SegmentedButton(
                            selected = round.difficulty == d,
                            onClick = { onChange(round.copy(difficulty = d)) },
                            shape = SegmentedButtonDefaults.itemShape(i, Difficulty.entries.size),
                            icon = {},
                        ) { Text(d.label(), maxLines = 1) }
                    }
                }
                val d = round.difficulty
                val detail = if (round.challenge == Challenge.SNIPPET) stringResource(
                    R.string.quiz_snippet_detail, Scoring.snippetMs(d) / 1000, Scoring.answerMs(d) / 1000,
                ) else stringResource(
                    R.string.quiz_slowmo_detail, "×%.2f".format(Scoring.slowmoStartSpeed(d)), Scoring.slowmoRampMs(d) / 1000,
                )
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }

            when (round.challenge) {
                Challenge.SNIPPET -> {
                    EditorLabel(stringResource(R.string.quiz_position))
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SnippetPosition.entries.forEach { p ->
                            FilterChip(selected = round.position == p, onClick = { onChange(round.copy(position = p)) }, label = { Text(p.label()) })
                        }
                    }
                }
                Challenge.SLOWMO -> SwitchRow(stringResource(R.string.quiz_tape), stringResource(R.string.quiz_tape_desc), round.tape) { onChange(round.copy(tape = it)) }
                Challenge.YEAR -> {
                    EditorLabel(stringResource(R.string.quiz_year_mode))
                    YearMode.entries.forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onChange(round.copy(yearMode = m)) }.padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = round.yearMode == m, onClick = { onChange(round.copy(yearMode = m)) })
                            Column {
                                Text(m.label(), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    stringResource(
                                        when (m) {
                                            YearMode.CHOICES -> R.string.quiz_year_choices_desc
                                            YearMode.DECADE_HINT -> R.string.quiz_year_decade_desc
                                            YearMode.FREE -> R.string.quiz_year_free_desc
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun EditorLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 6.dp),
    )
}
