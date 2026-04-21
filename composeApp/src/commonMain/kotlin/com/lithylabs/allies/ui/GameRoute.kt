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
    DisposableEffect(gameController) {
        onDispose { gameController.dispose() }
    }
    GameScreen(
        mapController = gameController.mapController,
        hudController = gameController.hudController,
        worldMap = worldMap,
        requiresReadyHandoff = gameController.requiresReadyHandoff,
        onExit = onExit,
    )
}
