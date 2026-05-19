package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

@Suppress("unused")
enum class AiObjectiveStatus {
    Active,
    Success,
    Replace,
    Failed,
}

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
        get() = this::class.simpleName ?: "Objective"

    /**
     * Returns this objective's priority for the current phase.
     *
     * -1 means the objective should not act in this phase.
     * 0..100 means selectable priority.
     */
    fun getPhaseStrength(session: Session): Int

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

    fun createDraftAction(
        session: Session,
        random: Random,
    ): GameAction =
        session.endPhaseAction()

    fun createAttackAction(
        session: Session,
        random: Random,
    ): GameAction =
        session.endPhaseAction()

    fun createFortifyAction(
        session: Session,
        random: Random,
    ): GameAction =
        session.endPhaseAction()
}

class InactiveAiObjective<Session : AiSession>(
    override val goal: AiGoal<Session>,
    override val commentName: String,
    reason: String,
) : AiObjective<Session> {
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = reason

    override fun getPhaseStrength(session: Session): Int = -1
}
