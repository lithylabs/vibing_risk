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

data class CurrentState(
    val turnIndex: Int,
    val roundNumber: Int,
    val playerId: Int,
    val phase: TurnPhase,
    val map: Map<String, CountryState>,
    val resources: Int,
    val resourceGain: Int,
)

data class UiState(
    val selectedCountry: String? = null,
    val targetCountry: String? = null,
    val troopSliderValue: Int = 1,
)

data class GameStateUpdate(
    val players: Map<Int, PlayerState> = emptyMap(),
    val playerOrder: List<Int> = emptyList(),
    val initialMap: Map<String, CountryState>? = null,
    val turns: List<PlayerTurn> = emptyList(),
    val cardDeck: List<RiskCard>? = null,
    val cardDiscards: List<RiskCard>? = null,
    val cardHands: Map<Int, List<RiskCard>> = emptyMap(),
    val nextCardTradeBonus: Int? = null,
)

data class PlayerState(
    val id: Int,
    val colorArgb: Int,
    val controller: PlayerController = PlayerController.Human,
)

data class CountryState(
    val ownerId: Int,
    val troopCount: Int,
)

enum class PlayerController {
    Human,
    RandomAi,
}

data class RiskCard(
    val id: String,
    val symbol: RiskCardSymbol,
    val countryId: String? = null,
)

enum class RiskCardSymbol {
    Infantry,
    Cavalry,
    Artillery,
    Wild,
}

enum class TurnPhase {
    Draft,
    Attack,
    Fortify,
}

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
