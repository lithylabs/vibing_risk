package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Goal to trade cards before drafting when a tradeable set is available.
 */
data object JeffreyTradeCardsGoal : AiGoal<JeffreyAiSession> {
    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyTradeCardsObjective(
                cardIds = session.context.tradeableCardIds.toList(),
                noTradeReason = if (
                    session.context.phase == TurnPhase.Draft &&
                    session.context.tradeableCardIds.size >= 3
                ) {
                    null
                } else if (session.context.phase == TurnPhase.Draft) {
                    "no tradeable card set"
                } else {
                    "not in draft phase"
                },
            )
        )
}

class JeffreyTradeCardsObjective(
    private val cardIds: List<String>,
    private val noTradeReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyTradeCardsGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = if (cardIds.size == 3) null else noTradeReason

    override fun commentReason(session: JeffreyAiSession): String =
        if (canTrade(session)) "tradeable set available" else noTradeReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        cardIds.takeIf { ids -> ids.isNotEmpty() }?.joinToString(",")

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus =
        when {
            lastAction is GameAction.TradeCards && lastAction.cardIds.toSet() == cardIds.toSet() -> {
                statusReason = "traded selected card set"
                AiObjectiveStatus.Success
            }
            canTrade(session) -> AiObjectiveStatus.Active
            session.context.phase == TurnPhase.Draft -> {
                statusReason = noTradeReason
                AiObjectiveStatus.NoAction
            }
            else -> AiObjectiveStatus.NoAction
        }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? =
        if (canTrade(session)) GameAction.TradeCards(
            actionIndex = session.context.nextActionIndex,
            cardIds = cardIds,
            playerId = session.memory.playerId,
        ) else null

    private fun canTrade(session: JeffreyAiSession): Boolean =
        session.context.phase == TurnPhase.Draft &&
            cardIds.size == 3 &&
            session.context.tradeableCardIds.containsAll(cardIds)
}
