package com.lithylabs.allies

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.*

@Composable
@Preview
fun App() {
    MaterialTheme {
        var screen by remember { mutableStateOf(AppScreen.HOME) }
        var playerCount by remember { mutableStateOf(GameLogic.DEFAULT_PLAYER_IDS.size) }
        var soloAgainstAi by remember { mutableStateOf(false) }
        when (screen) {
            AppScreen.HOME -> HomeScreen(
                playerCount = playerCount,
                soloAgainstAi = soloAgainstAi,
                onPlayerCountChange = { playerCount = it },
                onSoloAgainstAiChange = { soloAgainstAi = it },
                onStart = { screen = AppScreen.GAME },
            )
            AppScreen.GAME -> GameScreen(
                playerCount = playerCount,
                soloAgainstAi = soloAgainstAi,
                onExit = { screen = AppScreen.HOME },
            )
        }
    }
}
