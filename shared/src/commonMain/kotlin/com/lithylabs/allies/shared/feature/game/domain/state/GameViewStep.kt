package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

/**
 * A player-facing projection of a [GameStep], pairing the resolved action with the viewer-specific [GameView].
 */
@Serializable
data class GameViewStep(
    val action: GameAction,
    val view: GameView,
) {
    override fun toString(): String =
        "GameViewStep(actionIndex=${action.actionIndex}, actionType=${action.actionTypeName()})"
}
