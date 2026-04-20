package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.game.model.*

/**
 * A canonical step in a game's history, pairing a resolved action with the resulting full game state.
 */
data class GameStep(
    val action: GameAction,
    val gameState: GameState,
)
