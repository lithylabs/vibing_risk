package com.lithylabs.allies.game

data class CurrentState(
    val turnIndex: Int,
    val roundNumber: Int,
    val playerId: Int,
    val phase: TurnPhase,
    val map: Map<String, CountryState>,
    val resources: Int,
    val resourceGain: Int,
)
