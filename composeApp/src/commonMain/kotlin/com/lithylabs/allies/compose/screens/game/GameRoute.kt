package com.lithylabs.allies.compose.screens.game

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.lifecycle.viewmodel.compose.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.compose.screens.game.hud.*
import com.lithylabs.allies.compose.screens.game.map.*

@Composable
internal fun GameRoute(
    clientGameService: ClientGameService,
    gameId: String,
    playerIds: List<String>,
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
    val gameUiState by gameController.state.collectAsState()
    val activeSession = gameUiState.activeSession
    val message = gameUiState.message
    if (activeSession == null && message != null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(message.message)
        }
        return
    }
    if (activeSession == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }
    val sessionState by activeSession.state.collectAsState()
    val mapConfig = sessionState.mapConfig
    val controllerKey = "game:$gameId:${playerIds.joinToString(",")}"
    val mapController = viewModel(key = "$controllerKey:map") {
        MapController(activeSession, mapConfig, clientGameService.eventBus)
    }
    val hudController = viewModel(key = "$controllerKey:hud") {
        HudController(activeSession, mapController, mapConfig)
    }
    LaunchedEffect(activeSession, mapController, hudController) {
        mapController.attachSession(activeSession)
        hudController.attachSession(activeSession)
    }
    GameScreen(
        gameId = gameId,
        sessionController = activeSession,
        mapController = mapController,
        hudController = hudController,
        onExit = gameController::exit,
    )
    message?.let { message ->
        AlertDialog(
            onDismissRequest = gameController::dismissMessage,
            title = { Text(message.title) },
            text = { Text(message.message) },
            confirmButton = {
                TextButton(onClick = gameController::dismissMessage) {
                    Text("OK")
                }
            },
        )
    }
}
