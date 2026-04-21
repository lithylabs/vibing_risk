package com.lithylabs.allies.ui

import androidx.compose.runtime.*
import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

@Composable
internal fun GameRoute(
    game: Game,
    worldMap: MapConfig,
    onExit: () -> Unit,
) {
    val gameController = remember(game) { GameController(game) }
    val activeSessionController by gameController.activeSessionController.collectAsState()
    val mapController = remember(activeSessionController) {
        MapController(activeSessionController)
    }
    val hudController = remember(activeSessionController) {
        HudController(activeSessionController)
    }
    DisposableEffect(mapController, hudController) {
        onDispose {
            mapController.dispose()
            hudController.dispose()
        }
    }
    GameScreen(
        mapController = mapController,
        hudController = hudController,
        worldMap = worldMap,
        requiresReadyHandoff = gameController.requiresReadyHandoff,
        onExit = onExit,
    )
}
