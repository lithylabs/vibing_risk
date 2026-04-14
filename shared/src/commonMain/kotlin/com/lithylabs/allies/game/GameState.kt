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

sealed interface GameAction {
    val actionIndex: Int

    data class PlaceTroops(
        override val actionIndex: Int,
        val country: String,
        val numberTroops: Int,
    ) : GameAction

    data class TargetCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
    ) : GameAction

    data class AttackCountry(
        override val actionIndex: Int,
        val attackerCountry: String,
        val defenderCountry: String,
        val attackerTroops: Int = 0,
        val defenderTroops: Int = 0,
        val availableAttackers: Int = 0,
        val combatTroops: Int = 0,
        val winProbability: Double = 0.0,
        val randomRoll: Double = 0.0,
        val attackerLosses: Int = 0,
        val defenderLosses: Int = 0,
        val conquered: Boolean = false,
        val movedTroops: Int = 0,
        val resumesDraft: Boolean = false,
    ) : GameAction

    data class FortifyCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
        val numberTroops: Int = 1,
    ) : GameAction

    data class TradeCards(
        override val actionIndex: Int,
        val cardIds: List<String>,
        val troopBonus: Int = 0,
    ) : GameAction

    data class EndDraft(
        override val actionIndex: Int,
    ) : GameAction

    data class EndAttack(
        override val actionIndex: Int,
    ) : GameAction

    data class EndTurn(
        override val actionIndex: Int,
    ) : GameAction
}
