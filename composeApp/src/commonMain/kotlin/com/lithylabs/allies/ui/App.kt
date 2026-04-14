package com.lithylabs.allies.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.*
import com.lithylabs.allies.*
import com.lithylabs.allies.game.*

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

@Composable
private fun GameRoute(
    playerCount: Int,
    onExit: () -> Unit,
) {
    val worldMapState by produceState<MapConfig?>(initialValue = null) {
        value = loadMapConfig()
    }
    val worldMap = worldMapState ?: return
    val playerIds = remember(playerCount) {
        GameLogic.DEFAULT_PLAYER_IDS.take(playerCount.coerceIn(GameLogic.MIN_PLAYERS, GameLogic.MAX_PLAYERS))
    }
    val localPlayerId = playerIds.first()
    val playerControllers = remember(playerIds, localPlayerId) {
        playerIds.associateWith { playerId ->
            if (playerId == localPlayerId) {
                PlayerController.Human
            } else {
                PlayerController.RandomAi
            }
        }
    }
    val scope = rememberCoroutineScope()
    val controller = remember(worldMap, playerIds, playerControllers, scope) {
        val gameHost = LocalGameHost(
            initialGameState = GameLogic.initializeBoard(
                mapConfig = worldMap,
                playerIds = playerIds,
                playerControllers = playerControllers,
            ),
            mapConfig = worldMap,
            scope = scope,
        )
        ClientController(
            gameHost = gameHost,
            mapConfig = worldMap,
            playerId = localPlayerId,
        )
    }

    GameScreen(
        controller = controller,
        worldMap = worldMap,
        onExit = onExit,
    )
}
