package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class JeffreyTradeCardsGoalTest {
    @Test
    fun `creates strong trade plan during draft when tradeable cards are available`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 7,
                tradeableCardIds = mutableListOf("card-1", "card-2", "card-3"),
            ),
        )

        val plan = JeffreyTradeCardsGoal.createPlan(session)

        assertTrue(plan is JeffreyTradeCardsPlan)
        assertEquals(100, plan.strength)
        val action = plan.createAction(session, Random(1))
        assertTrue(action is GameAction.TradeCards)
        assertEquals(7, action.actionIndex)
        assertEquals(listOf("card-1", "card-2", "card-3"), action.cardIds)
    }

    @Test
    fun `does not create trade plan without tradeable cards`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 7,
            ),
        )

        assertNull(JeffreyTradeCardsGoal.createPlan(session))
    }
}
