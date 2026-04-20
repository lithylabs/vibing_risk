package com.lithylabs.allies.ui

import androidx.compose.runtime.*
import com.lithylabs.allies.*
import com.lithylabs.allies.shared.game.model.map.*

@Composable
internal fun GameRoute(
    game: Game,
    worldMap: MapConfig,
    onExit: () -> Unit,
) {
    GameScreen(
        game = game,
        worldMap = worldMap,
        onExit = onExit,
    )
}
