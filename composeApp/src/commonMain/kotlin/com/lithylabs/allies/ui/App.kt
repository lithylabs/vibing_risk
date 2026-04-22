package com.lithylabs.allies.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.*
import com.lithylabs.allies.*
import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*

@Composable
@Preview
fun App() {
    MaterialTheme {
        val localClientGameService = remember { LocalClientGameService() }
        val remoteClientGameService = remember { RemoteClientGameService() }
        var clientGameService by remember { mutableStateOf<ClientGameService?>(null) }
        var screen by remember { mutableStateOf(AppScreen.HOME) }
        var playerCount by remember { mutableStateOf(GameLogic.DEFAULT_PLAYER_IDS.size) }
        var playbackSpeed by remember { mutableStateOf(PlaybackSpeed.Normal) }
        var currentGameId by remember { mutableStateOf<String?>(null) }
        var currentPlayerIds by remember { mutableStateOf<List<Int>>(emptyList()) }
        when (screen) {
            AppScreen.HOME -> HomeScreen(
                playerCount = playerCount,
                onPlayerCountChange = { playerCount = it },
                onStartLocal = {
                    clientGameService = localClientGameService
                    val aiCount = (playerCount - 1).coerceAtLeast(0)
                    currentGameId = localClientGameService.createGame(
                        playerId = localClientGameService.playerId,
                        numberAis = aiCount,
                    )
                    currentPlayerIds = listOf(localClientGameService.playerId)
                    screen = AppScreen.GAME
                },
                onStartRemote = {
                    clientGameService = remoteClientGameService
                    val aiCount = (playerCount - 1).coerceAtLeast(1)
                    currentGameId = remoteClientGameService.createGame(
                        playerId = remoteClientGameService.playerId,
                        numberAis = aiCount,
                    )
                    currentPlayerIds = listOf(remoteClientGameService.playerId)
                    screen = AppScreen.GAME
                },
            )
            AppScreen.GAME -> GameRoute(
                clientGameService = clientGameService ?: return@MaterialTheme,
                gameId = currentGameId ?: return@MaterialTheme,
                playerIds = currentPlayerIds,
                playbackSpeed = playbackSpeed,
                onPlaybackSpeedChange = { playbackSpeed = it },
                onExit = {
                    currentGameId = null
                    currentPlayerIds = emptyList()
                    clientGameService = null
                    screen = AppScreen.HOME
                },
            )
        }
    }
}
