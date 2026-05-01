package com.lithylabs.allies.compose.screens.game

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.lifecycle.viewmodel.compose.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.app.*

@Composable
internal fun GameRoute(
    clientGameService: ClientGameService,
    gameId: String,
    playerIds: List<Int>,
) {
    val appContext = LocalAppContext.current
    val gameController = viewModel(key = "game:$gameId:${playerIds.joinToString(",")}") {
        GameControllerImpl(
            clientGameService = clientGameService,
            gameId = gameId,
            playerIds = playerIds,
            navController = appContext.navController,
        )
    }
    val isReady by gameController.isReadyState.collectAsState()
    val joinError by gameController.joinErrorState.collectAsState()
    val notificationMessage by gameController.notificationMessageState.collectAsState()
    if (joinError != null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(joinError ?: "Failed to join game")
        }
        return
    }
    if (!isReady) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }
    val playbackSpeed by gameController.playbackSpeedState.collectAsState()
    val sessionController by gameController.sessionControllerState.collectAsState()
    GameScreen(
        sessionController = sessionController ?: gameController.sessionController,
        mapController = gameController.mapController,
        hudController = gameController.hudController,
        worldMap = gameController.worldMap,
        requiresReadyHandoff = gameController.requiresReadyHandoff,
        playbackSpeed = playbackSpeed,
        onPlaybackSpeedChange = gameController::setPlaybackSpeed,
        notificationMessage = notificationMessage,
        onDismissNotificationMessage = gameController::dismissNotificationMessage,
        onExit = gameController::exit,
    )
}
