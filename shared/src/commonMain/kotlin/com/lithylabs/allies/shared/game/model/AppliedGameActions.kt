package com.lithylabs.allies.shared.game.model

data class AppliedGameActions(
    val gameState: GameState,
    val actions: List<GameAction>,
)
