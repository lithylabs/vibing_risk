package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

@Serializable
sealed interface GameAction {
    val actionIndex: Int
    val playerId: Int

    @Serializable
    data class StartGame(
        override val actionIndex: Int,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class StartTurn(
        override val actionIndex: Int,
        override val playerId: Int,
        val roundNumber: Int,
        val resources: Int,
    ) : GameAction

    @Serializable
    data class AdjustDraftTroops(
        override val actionIndex: Int,
        val country: String,
        val numberTroops: Int,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class TargetCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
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
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class MoveConqueredTroops(
        override val actionIndex: Int,
        val attackActionIndex: Int,
        val remainingTroops: Int,
        val movedTroops: Int,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class PlayerEliminated(
        override val actionIndex: Int,
        val eliminatedPlayerId: Int,
        val eliminatedByPlayerId: Int,
        val transferredCardIds: List<String>,
        override val playerId: Int = eliminatedByPlayerId,
    ) : GameAction

    @Serializable
    data class ResumeDraft(
        override val actionIndex: Int,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class AwardCard(
        override val actionIndex: Int,
        val awardedPlayerId: Int,
        val cardId: String,
        override val playerId: Int = awardedPlayerId,
    ) : GameAction

    @Serializable
    data class TargetFortifyCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class CancelFortify(
        override val actionIndex: Int,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class FortifyCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
        val numberTroops: Int = 1,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class TradeCards(
        override val actionIndex: Int,
        val cardIds: List<String>,
        val troopBonus: Int = 0,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class EndDraft(
        override val actionIndex: Int,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class EndAttack(
        override val actionIndex: Int,
        override val playerId: Int = 0,
    ) : GameAction

    @Serializable
    data class EndTurn(
        override val actionIndex: Int,
        override val playerId: Int = 0,
    ) : GameAction
}

fun GameAction.withPlayerId(
    playerId: Int,
): GameAction = when (this) {
    is GameAction.StartGame -> copy(playerId = playerId)
    is GameAction.StartTurn -> copy(playerId = playerId)
    is GameAction.AdjustDraftTroops -> copy(playerId = playerId)
    is GameAction.TargetCountry -> copy(playerId = playerId)
    is GameAction.AttackCountry -> copy(playerId = playerId)
    is GameAction.MoveConqueredTroops -> copy(playerId = playerId)
    is GameAction.PlayerEliminated -> copy(playerId = playerId)
    is GameAction.ResumeDraft -> copy(playerId = playerId)
    is GameAction.AwardCard -> copy(playerId = playerId)
    is GameAction.TargetFortifyCountry -> copy(playerId = playerId)
    is GameAction.CancelFortify -> copy(playerId = playerId)
    is GameAction.FortifyCountry -> copy(playerId = playerId)
    is GameAction.TradeCards -> copy(playerId = playerId)
    is GameAction.EndDraft -> copy(playerId = playerId)
    is GameAction.EndAttack -> copy(playerId = playerId)
    is GameAction.EndTurn -> copy(playerId = playerId)
}
