package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Goal to trade cards before drafting when a tradeable set is available.
 */
data object JeffreyTradeCardsGoal : AiGoal<JeffreyAiSession> {
    override fun createObjective(session: JeffreyAiSession): AiObjective<JeffreyAiSession> =
        if (
            session.context.phase == TurnPhase.Draft &&
            session.context.tradeableCardIds.isNotEmpty()
        ) {
            JeffreyTradeCardsObjective(cardIds = session.context.tradeableCardIds.toList())
        } else {
            InactiveAiObjective(
                goal = this,
                commentName = "TradeCards",
                reason = if (session.context.phase == TurnPhase.Draft) {
                    "no tradeable card set"
                } else {
                    "not in draft phase"
                },
            )
        }
}

class JeffreyTradeCardsObjective(
    private val cardIds: List<String>,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyTradeCardsGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = null
    override val commentName: String = "TradeCards"

    override fun commentReason(session: JeffreyAiSession): String =
        "tradeable set available"

    init {
        require(cardIds.size == 3) { "TradeCardsObjective requires exactly three cards." }
    }

    override fun getPhaseStrength(session: JeffreyAiSession): Int =
        if (
            status == AiObjectiveStatus.Active &&
            session.context.phase == TurnPhase.Draft &&
            session.context.tradeableCardIds.containsAll(cardIds)
        ) {
            100
        } else {
            -1
        }

    override fun evaluate(
        session: JeffreyAiSession,
        lastAction: GameAction,
    ): AiObjectiveEvaluation =
        if (lastAction is GameAction.TradeCards && lastAction.cardIds.toSet() == cardIds.toSet()) {
            AiObjectiveEvaluation(AiObjectiveStatus.Success, "traded selected card set")
        } else {
            AiObjectiveEvaluation(status, statusReason)
        }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction =
        GameAction.TradeCards(
            actionIndex = session.context.nextActionIndex,
            cardIds = cardIds,
            playerId = session.memory.playerId,
        )
}
