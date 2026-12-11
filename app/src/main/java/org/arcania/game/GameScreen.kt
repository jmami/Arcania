package org.arcania.game

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import org.arcania.ui.common.appViewModel

/** The music quiz section: its setup, or the game in progress. */
@Composable
fun GameScreen(contentPadding: PaddingValues) {
    val vm = appViewModel { GameViewModel(it) }
    val game by vm.game.collectAsState()
    val current = game
    if (current == null) GameSetupScreen(vm, contentPadding) else GamePlayScreen(vm, current)
}
