package com.lithylabs.allies.game

data class AppliedGameActions(
    val gameState: GameState,
    val actions: List<GameAction>,
)
