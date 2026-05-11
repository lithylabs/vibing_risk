package com.lithylabs.allies.compose.screens.app

import com.lithylabs.allies.*

data class GameNavigationState(
    val gameClient: GameClient,
    val gameId: String,
    val playerIds: List<String>,
)
