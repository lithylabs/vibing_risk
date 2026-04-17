package com.lithylabs.allies.ui

import androidx.compose.runtime.*
import com.lithylabs.allies.*
import com.lithylabs.allies.shared.game.logic.*
import com.lithylabs.allies.shared.game.model.map.*
import com.lithylabs.allies.shared.game.model.player.*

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
    val game = remember(worldMap, playerIds, playerControllers) {
        val initialGameState = GameLogic.initializeBoard(
            mapConfig = worldMap,
            playerIds = playerIds,
            playerControllers = playerControllers,
        )
        LocalGame(
            initialGameState = initialGameState,
            mapConfig = worldMap,
        )
    }

    GameScreen(
        game = game,
        worldMap = worldMap,
        onExit = onExit,
    )
}
