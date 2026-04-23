package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * The persisted game aggregate, consisting of the initial state and the ordered timeline of [GameStep] records.
 */
data class GameEntity(
    val id: String,
    val mapConfig: MapConfig,
    val initialGameState: GameState,
    val steps: List<GameStep>,
) {
    val gameState: GameState
        get() = steps.lastOrNull()?.gameState ?: initialGameState

    val actions: List<GameAction>
        get() = steps.map(GameStep::action)
}
