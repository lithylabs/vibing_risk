package com.lithylabs.allies.ui

import com.lithylabs.allies.*

data class GameNavigationState(
    val clientGameService: ClientGameService,
    val gameId: String,
    val playerIds: List<Int>,
)
