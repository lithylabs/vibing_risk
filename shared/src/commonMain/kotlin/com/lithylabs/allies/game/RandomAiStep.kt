package com.lithylabs.allies.game

sealed interface RandomAiStep {
    data class ApplyAction(
        val action: GameAction,
    ) : RandomAiStep

    data object EndTurn : RandomAiStep
}
