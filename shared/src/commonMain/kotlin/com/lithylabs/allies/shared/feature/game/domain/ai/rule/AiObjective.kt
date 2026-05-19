package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

@Suppress("unused")
enum class AiObjectiveStatus {
    Active,
    NoAction,
    Success,
    Replace,
    Failed,
}

val AiObjectiveStatus.isOpen: Boolean
    get() = this == AiObjectiveStatus.Active || this == AiObjectiveStatus.NoAction

data class AiObjectiveEvaluation(
    val status: AiObjectiveStatus,
    val reason: String? = null,
)

/**
 * Concrete turn objective that can produce phase-specific game actions.
 */
interface AiObjective<Session : AiSession> {
    val goal: AiGoal<Session>

    var status: AiObjectiveStatus
    var statusReason: String?

    val commentName: String
        get() = (this::class.simpleName ?: "Objective")
            .removePrefix("Jeffrey")
            .removeSuffix("Objective")

    /**
     * Updates this objective from the latest applied action.
     */
    fun evaluate(
        session: Session,
        lastAction: GameAction,
    ): AiObjectiveEvaluation =
        AiObjectiveEvaluation(status = status, reason = statusReason)

    fun commentReason(session: Session): String? =
        statusReason

    fun commentDecision(session: Session): String? =
        null

    fun hasDraftAction(session: Session): Boolean =
        false

    fun hasAttackAction(session: Session): Boolean =
        false

    fun hasFortifyAction(session: Session): Boolean =
        false

    fun createDraftAction(
        session: Session,
        random: Random,
    ): GameAction? =
        null

    fun createAttackAction(
        session: Session,
        random: Random,
    ): GameAction? =
        null

    fun createFortifyAction(
        session: Session,
        random: Random,
    ): GameAction? =
        null
}
