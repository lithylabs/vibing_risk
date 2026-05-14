package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Goal to trade cards before drafting when a tradeable set is available.
 */
data object JeffreyTradeCardsGoal : AiGoal<JeffreyAiSession> {
    override fun createPlan(session: JeffreyAiSession): AiPlan<JeffreyAiSession>? =
        if (
            session.context.phase == TurnPhase.Draft &&
            session.context.tradeableCardIds.isNotEmpty()
        ) {
            JeffreyTradeCardsPlan(cardIds = session.context.tradeableCardIds.toList())
        } else {
            null
        }
}

class JeffreyTradeCardsPlan(
    private val cardIds: List<String>,
) : AiPlan<JeffreyAiSession> {
    override val strength: Int = 100

    init {
        require(cardIds.size == 3) { "TradeCardsPlan requires exactly three cards." }
    }

    override fun isFeasible(session: JeffreyAiSession): Boolean =
        session.context.phase == TurnPhase.Draft &&
            session.context.tradeableCardIds.containsAll(cardIds)

    override fun createAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction =
        GameAction.TradeCards(
            actionIndex = session.context.nextActionIndex,
            cardIds = cardIds,
            playerId = session.memory.playerId,
        )
}
