package com.lithylabs.allies.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.*
import com.lithylabs.allies.*
import com.lithylabs.allies.local.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*

@Composable
@Preview
fun App() {
    MaterialTheme {
        val worldMapState by produceState<MapConfig?>(initialValue = null) {
            value = loadMapConfig()
        }
        val worldMap = worldMapState ?: return@MaterialTheme
        val scope = rememberCoroutineScope()
        val updateSubscriptionHub = remember { LocalUpdateSubscriptionHub() }
        val gameApi = remember(worldMap, updateSubscriptionHub) {
            SimulatedGameApi(
                lambda = SimulatedGameServiceLambda(
                    mapConfig = worldMap,
                    updateSubscriptionHub = updateSubscriptionHub,
                )
            )
        }
        var screen by remember { mutableStateOf(AppScreen.HOME) }
        var playerCount by remember { mutableStateOf(GameLogic.DEFAULT_PLAYER_IDS.size) }
        var currentGame by remember { mutableStateOf<Game?>(null) }
        when (screen) {
            AppScreen.HOME -> HomeScreen(
                playerCount = playerCount,
                onPlayerCountChange = { playerCount = it },
                onStartLocal = {
                    val playerIds = GameLogic.DEFAULT_PLAYER_IDS.take(
                        playerCount.coerceIn(GameLogic.MIN_PLAYERS, GameLogic.MAX_PLAYERS)
                    )
                    val localPlayerId = playerIds.first()
                    val playerControllers = playerIds.associateWith { playerId ->
                        if (playerId == localPlayerId) {
                            PlayerController.Human
                        } else {
                            PlayerController.RandomAi
                        }
                    }
                    currentGame = LocalGame(
                        playerIds = playerIds,
                        playerControllers = playerControllers,
                        mapConfig = worldMap,
                        scope = scope,
                    )
                    screen = AppScreen.GAME
                },
                onStartRemote = {
                    scope.launch {
                        val response = gameApi.createAiGame(
                            GameServiceRequest.CreateAiGame(
                                aiCount = (playerCount - 1).coerceAtLeast(1),
                            )
                        )
                        currentGame = RemoteGame(
                            gameApi = gameApi,
                            updateSubscriptionHub = updateSubscriptionHub,
                            bootstrap = response.bootstrap,
                            scope = scope,
                            mapConfig = worldMap,
                        )
                        screen = AppScreen.GAME
                    }
                },
            )
            AppScreen.GAME -> GameRoute(
                game = currentGame ?: return@MaterialTheme,
                worldMap = worldMap,
                onExit = {
                    currentGame = null
                    screen = AppScreen.HOME
                },
            )
        }
    }
}
