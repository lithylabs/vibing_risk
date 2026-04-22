package com.lithylabs.allies.ui

import androidx.compose.runtime.*
import com.lithylabs.allies.*

@Composable
internal fun GameRoute(
    clientGameService: ClientGameService,
    gameId: String,
    playerIds: List<Int>,
    playbackSpeed: PlaybackSpeed,
    onPlaybackSpeedChange: (PlaybackSpeed) -> Unit,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val gameController = remember(clientGameService, gameId, playerIds, scope) {
        GameController(
            clientGameService = clientGameService,
            gameId = gameId,
            playerIds = playerIds,
            scope = scope,
            initialPlaybackSpeed = playbackSpeed,
        )
    }
    LaunchedEffect(gameController, playbackSpeed) {
        gameController.setPlaybackSpeed(playbackSpeed)
    }
    DisposableEffect(gameController) {
        onDispose { gameController.dispose() }
    }
    GameScreen(
        mapController = gameController.mapController,
        hudController = gameController.hudController,
        worldMap = gameController.worldMap,
        requiresReadyHandoff = gameController.requiresReadyHandoff,
        playbackSpeed = playbackSpeed,
        onPlaybackSpeedChange = onPlaybackSpeedChange,
        onExit = onExit,
    )
}
