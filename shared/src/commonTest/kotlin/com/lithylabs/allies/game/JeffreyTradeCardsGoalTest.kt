package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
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

    @Test
    fun `completed trade clears stale trade context and does not reactivate`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 7,
                cardResourceGain = 6,
                tradeableCardIds = mutableListOf("card-1", "card-2", "card-3"),
            ),
        )
        val objective = JeffreyTradeCardsGoal.createObjectives(session).single()
        val tradeAction = GameAction.TradeCards(
            actionIndex = 7,
            cardIds = listOf("card-1", "card-2", "card-3"),
            playerId = "0",
        )

        val status = objective.processLastMove(
            session = session,
            lastAction = tradeAction,
            objectives = listOf(objective),
        )
        session.context.tradeableCardIds += listOf("card-1", "card-2", "card-3")

        assertEquals(AiObjectiveStatus.Success, status)
        assertEquals(0, session.context.cardResourceGain)
        assertEquals(
            AiObjectiveStatus.Success,
            objective.processLastMove(
                session = session,
                lastAction = GameAction.AdjustDraftTroops(
                    actionIndex = 8,
                    country = "alaska",
                    numberTroops = 1,
                    playerId = "0",
                ),
                objectives = listOf(objective),
            )
        )
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `sync turn state refreshes tradeable cards for objective created before kill cards were gained`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Attack,
                nextActionIndex = 7,
            ),
        )
        val objective = JeffreyTradeCardsGoal.createObjectives(session).single()
        val cards = listOf(
            RiskCard(
                id = RiskCardIds.country("a", RiskCardSymbol.Infantry),
                symbol = RiskCardSymbol.Infantry,
                countryId = "a",
            ),
            RiskCard(
                id = RiskCardIds.country("b", RiskCardSymbol.Cavalry),
                symbol = RiskCardSymbol.Cavalry,
                countryId = "b",
            ),
            RiskCard(
                id = RiskCardIds.country("c", RiskCardSymbol.Artillery),
                symbol = RiskCardSymbol.Artillery,
                countryId = "c",
            ),
        )

        session.syncTurnState(
            gameState = GameState(
                nextActionIndex = 8,
                players = listOf(
                    PlayerState(id = "0", colorPaletteIndex = 0, cards = cards),
                    PlayerState(id = "1", colorPaletteIndex = 1),
                ),
                map = mapOf(
                    "a" to CountryState(ownerId = "0", troopCount = 1),
                    "b" to CountryState(ownerId = "1", troopCount = 1),
                ),
                nextCardTradeBonus = 8,
                turnIndex = 0,
                roundNumber = 1,
                phase = TurnPhase.Draft,
                currentPlayerId = "0",
                playerResources = 0,
                playerResourceGain = 0,
            ),
            action = GameAction.AttackCountry(
                actionIndex = 7,
                attackerCountry = "a",
                defenderCountry = "b",
                conquered = true,
                resumedDraft = true,
                playerId = "0",
            ),
        )

        assertEquals(cards.map(RiskCard::id), session.context.tradeableCardIds)
        assertEquals(8, session.context.cardResourceGain)
        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null, listOf(objective)))
        val action = objective.createDraftAction(session, Random(1))

        assertTrue(action is GameAction.TradeCards)
        assertEquals(8, action.actionIndex)
        assertEquals(cards.map(RiskCard::id), action.cardIds)
    }
}
