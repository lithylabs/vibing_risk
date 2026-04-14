package com.lithylabs.allies.ui

import androidx.compose.runtime.*
import com.lithylabs.allies.*
import com.lithylabs.allies.game.*

@Composable
internal fun GameRoute(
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
