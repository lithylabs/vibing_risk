package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

@Serializable
sealed interface GameAction {
    val actionIndex: Int
    val playerId: String
    val comment: String?

    @Serializable
    data class StartGame(
        override val actionIndex: Int,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class AdjustDraftTroops(
        override val actionIndex: Int,
        val country: String,
        val numberTroops: Int,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class TargetCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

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
        val attackerLosses: Int = 0,
        val defenderLosses: Int = 0,
        val conquered: Boolean = false,
        val movedTroops: Int = 0,
        val defenderOwnerId: String? = null,
        val killedPlayerId: String? = null,
        val conquestCards: List<String> = emptyList(),
        val resumedDraft: Boolean = false,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class AdjustAttackMove(
        override val actionIndex: Int,
        val attackerCountry: String,
        val defenderCountry: String,
        val remainingTroops: Int,
        val movedTroops: Int,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class TargetFortifyCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class CancelFortify(
        override val actionIndex: Int,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class FortifyCountry(
        override val actionIndex: Int,
        val sourceCountry: String,
        val targetCountry: String,
        val numberTroops: Int = 1,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class TradeCards(
        override val actionIndex: Int,
        val cardIds: List<String>,
        val troopBonus: Int = 0,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class EndDraft(
        override val actionIndex: Int,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class EndAttack(
        override val actionIndex: Int,
        override val playerId: String = "0",
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }

    @Serializable
    data class EndTurn(
        override val actionIndex: Int,
        override val playerId: String = "0",
        val nextPlayerId: String = playerId,
        val awardedCardId: String? = null,
        override val comment: String? = null,
    ) : GameAction {
        override fun toString(): String =
            gameActionToString(actionIndex, actionTypeName())
    }
}

fun GameAction.actionTypeName(): String =
    when (this) {
        is GameAction.StartGame -> "StartGame"
        is GameAction.AdjustDraftTroops -> "AdjustDraftTroops"
        is GameAction.TargetCountry -> "TargetCountry"
        is GameAction.AttackCountry -> "AttackCountry"
        is GameAction.AdjustAttackMove -> "AdjustAttackMove"
        is GameAction.TargetFortifyCountry -> "TargetFortifyCountry"
        is GameAction.CancelFortify -> "CancelFortify"
        is GameAction.FortifyCountry -> "FortifyCountry"
        is GameAction.TradeCards -> "TradeCards"
        is GameAction.EndDraft -> "EndDraft"
        is GameAction.EndAttack -> "EndAttack"
        is GameAction.EndTurn -> "EndTurn"
    }

private fun gameActionToString(
    actionIndex: Int,
    actionType: String,
): String =
    "GameAction(actionIndex=$actionIndex, actionType=$actionType)"

fun GameAction.withPlayerId(
    playerId: String,
): GameAction = when (this) {
    is GameAction.StartGame -> copy(playerId = playerId)
    is GameAction.AdjustDraftTroops -> copy(playerId = playerId)
    is GameAction.TargetCountry -> copy(playerId = playerId)
    is GameAction.AttackCountry -> copy(playerId = playerId)
    is GameAction.AdjustAttackMove -> copy(playerId = playerId)
    is GameAction.TargetFortifyCountry -> copy(playerId = playerId)
    is GameAction.CancelFortify -> copy(playerId = playerId)
    is GameAction.FortifyCountry -> copy(playerId = playerId)
    is GameAction.TradeCards -> copy(playerId = playerId)
    is GameAction.EndDraft -> copy(playerId = playerId)
    is GameAction.EndAttack -> copy(playerId = playerId)
    is GameAction.EndTurn -> copy(playerId = playerId)
}

fun GameAction.withComment(comment: String): GameAction = when (this) {
    is GameAction.StartGame -> copy(comment = comment)
    is GameAction.AdjustDraftTroops -> copy(comment = comment)
    is GameAction.TargetCountry -> copy(comment = comment)
    is GameAction.AttackCountry -> copy(comment = comment)
    is GameAction.AdjustAttackMove -> copy(comment = comment)
    is GameAction.TargetFortifyCountry -> copy(comment = comment)
    is GameAction.CancelFortify -> copy(comment = comment)
    is GameAction.FortifyCountry -> copy(comment = comment)
    is GameAction.TradeCards -> copy(comment = comment)
    is GameAction.EndDraft -> copy(comment = comment)
    is GameAction.EndAttack -> copy(comment = comment)
    is GameAction.EndTurn -> copy(comment = comment)
}

fun GameAction.withoutComment(): GameAction = when (this) {
    is GameAction.StartGame -> copy(comment = null)
    is GameAction.AdjustDraftTroops -> copy(comment = null)
    is GameAction.TargetCountry -> copy(comment = null)
    is GameAction.AttackCountry -> copy(comment = null)
    is GameAction.AdjustAttackMove -> copy(comment = null)
    is GameAction.TargetFortifyCountry -> copy(comment = null)
    is GameAction.CancelFortify -> copy(comment = null)
    is GameAction.FortifyCountry -> copy(comment = null)
    is GameAction.TradeCards -> copy(comment = null)
    is GameAction.EndDraft -> copy(comment = null)
    is GameAction.EndAttack -> copy(comment = null)
    is GameAction.EndTurn -> copy(comment = null)
}
