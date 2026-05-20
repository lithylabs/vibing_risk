package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class JeffreyRandomDraftObjectiveTest {
    @Test
    fun `random draft objective can create fallback action`() {
        val objective = JeffreyRandomDraftObjective(
            totalTroops = 1,
            candidateCountries = listOf("a"),
        )
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 1,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a")),
            ),
        )

        assertNotNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `does not place more than calculated cap in any country`() {
        val objective = JeffreyRandomDraftObjective(
            totalTroops = 20,
            candidateCountries = listOf("a", "b", "c", "d"),
        )
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 20,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a", "b", "c", "d")),
            ),
        )
        val placements = mutableMapOf<String, Int>()

        repeat(20) {
            val action = objective.createDraftAction(session, Random(1 + it))
            assertTrue(action is GameAction.AdjustDraftTroops)
            placements[action.country] = (placements[action.country] ?: 0) + action.numberTroops
        }

        session.context.draftTroopsRemaining = 0
        assertNull(objective.createDraftAction(session, Random(1)))
        assertTrue(placements.values.all { placedTroops -> placedTroops <= 6 })
        assertEquals(20, placements.values.sum())
    }

    @Test
    fun `uses minimum cap of three troops per country for small drafts`() {
        val objective = JeffreyRandomDraftObjective(
            totalTroops = 4,
            candidateCountries = listOf("a", "b", "c", "d"),
        )
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 4,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a", "b", "c", "d")),
            ),
        )
        val placements = mutableMapOf<String, Int>()

        repeat(4) {
            val action = objective.createDraftAction(session, Random(4 + it))
            assertTrue(action is GameAction.AdjustDraftTroops)
            placements[action.country] = (placements[action.country] ?: 0) + action.numberTroops
        }

        session.context.draftTroopsRemaining = 0
        assertNull(objective.createDraftAction(session, Random(1)))
        assertTrue(placements.values.all { placedTroops -> placedTroops <= 3 })
        assertEquals(4, placements.values.sum())
    }

    @Test
    fun `remains feasible until all specified troops are placed`() {
        val objective = JeffreyRandomDraftObjective(
            totalTroops = 3,
            candidateCountries = listOf("a", "b"),
        )

        (3 downTo 1).forEachIndexed { index, remainingTroops ->
            val session = JeffreyAiSession(
                memory = JeffreyMemory(playerId = "0"),
                context = JeffreyAiContext(
                    phase = TurnPhase.Draft,
                    nextActionIndex = index,
                    draftTroopsRemaining = remainingTroops,
                    ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a", "b")),
                ),
            )

            assertTrue(objective.createDraftAction(session, Random(index)) is GameAction.AdjustDraftTroops)
        }

        val completedSession = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 3,
                draftTroopsRemaining = 0,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a", "b")),
            ),
        )
        assertNull(objective.createDraftAction(completedSession, Random(1)))
    }

    @Test
    fun `continues drafting when live resources exceed original objective total`() {
        val objective = JeffreyRandomDraftObjective(
            totalTroops = 3,
            candidateCountries = listOf("a", "b"),
        )
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 7,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a", "b")),
            ),
        )

        repeat(7) { index ->
            session.context.nextActionIndex = index
            session.context.draftTroopsRemaining = 7 - index
            assertTrue(objective.createDraftAction(session, Random(index)) is GameAction.AdjustDraftTroops)
        }

        session.context.draftTroopsRemaining = 0
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `uses owned countries after preferred distribution cap is exhausted`() {
        val objective = JeffreyRandomDraftObjective(
            totalTroops = 1,
            candidateCountries = listOf("a"),
        )
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 5,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a")),
            ),
        )

        repeat(5) { index ->
            session.context.nextActionIndex = index
            session.context.draftTroopsRemaining = 5 - index
            val action = objective.createDraftAction(session, Random(index))
            assertTrue(action is GameAction.AdjustDraftTroops)
            assertEquals("a", action.country)
        }
    }
}
