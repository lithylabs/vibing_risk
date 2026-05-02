package com.lithylabs.allies.compose.screens.app

import com.lithylabs.allies.*

data class GameNavigationState(
    val clientGameService: ClientGameService,
    val gameId: String,
    val playerIds: List<String>,
)
