package com.lithylabs.allies.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.*
import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

@Composable
@Preview
fun App() {
    MaterialTheme {
        val worldMapState by produceState<MapConfig?>(initialValue = null) {
            value = loadMapConfig()
        }
        val worldMap = worldMapState ?: return@MaterialTheme
        val clientGameService = remember { LocalClientGameService() }
        SideEffect {
            clientGameService.configureMap(worldMap)
        }
        var screen by remember { mutableStateOf(AppScreen.HOME) }
        var playerCount by remember { mutableStateOf(GameLogic.DEFAULT_PLAYER_IDS.size) }
        var currentGameId by remember { mutableStateOf<String?>(null) }
        var currentPlayerIds by remember { mutableStateOf<List<Int>>(emptyList()) }
        when (screen) {
            AppScreen.HOME -> HomeScreen(
                playerCount = playerCount,
                onPlayerCountChange = { playerCount = it },
                onStartLocal = {
                    val aiCount = (playerCount - 1).coerceAtLeast(0)
                    currentGameId = clientGameService.createGame(
                        playerId = clientGameService.playerId,
                        numberAis = aiCount,
                    )
                    currentPlayerIds = listOf(clientGameService.playerId) + (0 until aiCount)
                    screen = AppScreen.GAME
                },
                onStartRemote = {
                    val aiCount = (playerCount - 1).coerceAtLeast(1)
                    currentGameId = clientGameService.createGame(
                        playerId = clientGameService.playerId,
                        numberAis = aiCount,
                    )
                    currentPlayerIds = listOf(clientGameService.playerId) + (0 until aiCount)
                    screen = AppScreen.GAME
                },
            )
            AppScreen.GAME -> GameRoute(
                clientGameService = clientGameService,
                gameId = currentGameId ?: return@MaterialTheme,
                playerIds = currentPlayerIds,
                onExit = {
                    currentGameId = null
                    currentPlayerIds = emptyList()
                    screen = AppScreen.HOME
                },
            )
        }
    }
}
