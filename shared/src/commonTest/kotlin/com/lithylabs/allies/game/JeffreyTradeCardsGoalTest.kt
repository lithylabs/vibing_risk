package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class JeffreyTradeCardsGoalTest {
    @Test
    fun `creates strong trade objective during draft when tradeable cards are available`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 7,
                tradeableCardIds = mutableListOf("card-1", "card-2", "card-3"),
            ),
        )

        val objective = JeffreyTradeCardsGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyTradeCardsObjective)
        val action = objective.createDraftAction(session, Random(1))
        assertTrue(action is GameAction.TradeCards)
        assertEquals(7, action.actionIndex)
        assertEquals(listOf("card-1", "card-2", "card-3"), action.cardIds)
    }

    @Test
    fun `creates inactive trade objective without tradeable cards`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 7,
            ),
        )

        val objective = JeffreyTradeCardsGoal.createObjectives(session).single()

        assertEquals("TradeCards", objective.commentName)
        assertEquals("no tradeable card set", objective.commentReason(session))
        assertNull(objective.createDraftAction(session, Random(1)))
    }
}
