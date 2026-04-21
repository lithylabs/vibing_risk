package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class AppliedGameSteps(
    val steps: List<GameStep>,
) {
    val gameState: GameState
        get() = steps.last().gameState

    val actions: List<GameAction>
        get() = steps.map(GameStep::action)
}
