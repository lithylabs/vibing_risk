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
    val joinError by gameController.joinErrorState.collectAsState()
    val sessionController by gameController.sessionControllerState.collectAsState()
    if (joinError != null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(joinError ?: "Failed to join game")
        }
        return
    }
    if (sessionController == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }
    val activeSession = sessionController ?: return
    val sessionState by activeSession.state.collectAsState()
    val mapConfig = sessionState.mapConfig
    val mapController = remember(mapConfig) {
        MapController(activeSession, mapConfig)
    }
    val hudController = remember(mapController, mapConfig) {
        HudController(activeSession, mapController, mapConfig)
    }
    DisposableEffect(mapController, hudController) {
        onDispose {
            mapController.dispose()
            hudController.dispose()
        }
    }
    LaunchedEffect(activeSession, mapController, hudController) {
        mapController.attachSession(activeSession)
        hudController.attachSession(activeSession)
    }
    LaunchedEffect(gameController, mapController, hudController) {
        gameController.events.collect { event ->
            when (event) {
                is GameControllerEvent.StateReset -> {
                    if (event.resetActiveSession) {
                        mapController.reset()
                    }
                    hudController.showStateResetNotification()
                }
            }
        }
    }
    GameScreen(
        sessionController = activeSession,
        mapController = mapController,
        hudController = hudController,
        onExit = gameController::exit,
    )
}
