package com.lithylabs.allies.game

data class PlayerTurn(
    val turnIndex: Int,
    val roundNumber: Int,
    val playerId: Int,
    val startingMap: Map<String, CountryState>,
    val startingResources: Int,
    val resourceGain: Int,
    val actions: List<GameAction> = emptyList(),
    val completed: Boolean = false,
)
