package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.game.model.*

sealed interface RandomAiStep {
    data class ApplyAction(
        val action: GameAction,
    ) : RandomAiStep

    data object EndTurn : RandomAiStep
}
