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
        val initialGameState = GameLogic.initializeBoard(
            mapConfig = worldMap,
            playerIds = playerIds,
            playerControllers = playerControllers,
        )
        val initialActions = GameLogic.initialActions(initialGameState)
        val gameId = "local"
        val broadcaster = StateFlowGameBroadcaster(initialActions)
        val commandService = GameCommandService(
            gameStore = InMemoryGameStore(
                StoredGame(
                    id = gameId,
                    gameState = initialGameState,
                    actions = initialActions,
                ),
            ),
            gameBroadcaster = broadcaster,
            mapConfig = worldMap,
        )
        ClientController(
            actions = broadcaster.actions,
            scope = scope,
            submitActionToHost = { action -> commandService.submitAction(gameId, action) },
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
