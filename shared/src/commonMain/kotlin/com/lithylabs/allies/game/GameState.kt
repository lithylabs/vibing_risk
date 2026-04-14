package com.lithylabs.allies.game

data class GameState(
    val players: Map<Int, PlayerState>,
    val playerOrder: List<Int> = players.keys.toList(),
    val initialMap: Map<String, CountryState>,
    val turns: List<PlayerTurn>,
    val cardDeck: List<RiskCard> = emptyList(),
    val cardDiscards: List<RiskCard> = emptyList(),
    val cardHands: Map<Int, List<RiskCard>> = players.keys.associateWith { emptyList() },
    val nextCardTradeBonus: Int = 4,
)
