package com.lithylabs.allies.shared.game.host.store

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.game.model.*


data class StoredGame(
    val id: String,
    val initialGameState: GameState,
    val gameState: GameState,
    val actions: List<GameAction>,
)
