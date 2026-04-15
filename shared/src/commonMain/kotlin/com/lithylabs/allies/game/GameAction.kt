package com.lithylabs.allies.game

sealed interface GameAction {
    val actionIndex: Int

    data class InitializeGame(
        override val actionIndex: Int,
        val players: Map<Int, PlayerState>,
        val playerOrder: List<Int>,
        val initialMap: Map<String, CountryState>,
        val cardDeck: List<RiskCard>,
        val cardHands: Map<Int, List<RiskCard>>,
        val nextCardTradeBonus: Int,
    ) : GameAction

    data class StartTurn(
        override val actionIndex: Int,
        val playerId: Int,
        val roundNumber: Int,
        val resources: Int,
    ) : GameAction

    data class AdjustDraftTroops(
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
    ) : GameAction

    data class MoveConqueredTroops(
        override val actionIndex: Int,
        val attackActionIndex: Int,
        val remainingTroops: Int,
        val movedTroops: Int,
    ) : GameAction

    data class PlayerEliminated(
        override val actionIndex: Int,
        val playerId: Int,
        val eliminatedByPlayerId: Int,
        val transferredCardIds: List<String>,
    ) : GameAction

    data class ResumeDraft(
        override val actionIndex: Int,
    ) : GameAction

    data class AwardCard(
        override val actionIndex: Int,
        val playerId: Int,
        val cardId: String,
    ) : GameAction

    data class TargetFortifyCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
    ) : GameAction

    data class CancelFortify(
        override val actionIndex: Int,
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
