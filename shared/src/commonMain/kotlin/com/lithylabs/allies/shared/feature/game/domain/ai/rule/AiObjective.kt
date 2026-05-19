package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

@Suppress("unused")
enum class AiObjectiveStatus {
    Active,
    NoAction,
    Success,
}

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
     * Processes the latest applied action and updates this objective's current phase status.
     */
    fun processLastMove(
        session: Session,
        lastAction: GameAction?,
        objectives: List<AiObjective<Session>> = emptyList(),
    ): AiObjectiveStatus =
        status

    fun commentReason(session: Session): String? =
        statusReason

    fun commentDecision(session: Session): String? =
        null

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
