package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

/**
 * A canonical step in a game's history, pairing a resolved action with the resulting full game state.
 */
@Serializable
data class GameStep(
    val action: GameAction,
    val gameState: GameState,
) {
    override fun toString(): String =
        "GameStep(action=$action)"
}
