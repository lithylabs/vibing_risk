package com.lithylabs.allies

import com.lithylabs.allies.game.*

data class StoredGame(
    val id: String,
    val gameState: GameState,
    val actions: List<GameAction>,
)
