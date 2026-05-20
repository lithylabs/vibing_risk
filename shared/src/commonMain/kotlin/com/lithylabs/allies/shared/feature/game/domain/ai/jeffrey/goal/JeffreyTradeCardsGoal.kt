package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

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
