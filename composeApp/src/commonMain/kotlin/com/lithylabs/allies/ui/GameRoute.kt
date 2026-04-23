package com.lithylabs.allies.ui

import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.*
import com.lithylabs.allies.*

@Composable
internal fun GameRoute(
    clientGameService: ClientGameService,
    gameId: String,
    playerIds: List<Int>,
) {
    val appContext = LocalAppContext.current
    val gameController = viewModel(key = "game:$gameId:${playerIds.joinToString(",")}") {
        GameController(
            clientGameService = clientGameService,
            gameId = gameId,
            playerIds = playerIds,
            navController = appContext.navController,
        )
    }
    val playbackSpeed by gameController.playbackSpeedState.collectAsState()
    GameScreen(
        mapController = gameController.mapController,
        hudController = gameController.hudController,
        worldMap = gameController.worldMap,
        requiresReadyHandoff = gameController.requiresReadyHandoff,
        playbackSpeed = playbackSpeed,
        onPlaybackSpeedChange = gameController::setPlaybackSpeed,
        onExit = gameController::exit,
    )
}
