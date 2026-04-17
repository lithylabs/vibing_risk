package com.lithylabs.allies.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.*
import com.lithylabs.allies.shared.game.logic.*

@Composable
@Preview
fun App() {
    MaterialTheme {
        var screen by remember { mutableStateOf(AppScreen.HOME) }
        var playerCount by remember { mutableStateOf(GameLogic.DEFAULT_PLAYER_IDS.size) }
        when (screen) {
            AppScreen.HOME -> HomeScreen(
                playerCount = playerCount,
                onPlayerCountChange = { playerCount = it },
                onStart = { screen = AppScreen.GAME },
            )
            AppScreen.GAME -> GameRoute(
                playerCount = playerCount,
                onExit = { screen = AppScreen.HOME },
            )
        }
    }
}
