package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class JeffreyRandomDraftPlanTest {
    @Test
    fun `random draft plan has fallback strength`() {
        val plan = JeffreyRandomDraftPlan(
            totalTroops = 1,
            candidateCountries = listOf("a"),
        )

        assertEquals(0, plan.strength)
    }

    @Test
    fun `does not place more than calculated cap in any country`() {
        val plan = JeffreyRandomDraftPlan(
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
            assertTrue(plan.isFeasible(session))
            val action = plan.createAction(session, Random(1 + it))
            assertTrue(action is GameAction.AdjustDraftTroops)
            placements[action.country] = (placements[action.country] ?: 0) + action.numberTroops
        }

        assertFalse(plan.isFeasible(session))
        assertTrue(placements.values.all { placedTroops -> placedTroops <= 6 })
        assertEquals(20, placements.values.sum())
    }

    @Test
    fun `uses minimum cap of three troops per country for small drafts`() {
        val plan = JeffreyRandomDraftPlan(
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
            assertTrue(plan.isFeasible(session))
            val action = plan.createAction(session, Random(4 + it))
            assertTrue(action is GameAction.AdjustDraftTroops)
            placements[action.country] = (placements[action.country] ?: 0) + action.numberTroops
        }

        assertFalse(plan.isFeasible(session))
        assertTrue(placements.values.all { placedTroops -> placedTroops <= 3 })
        assertEquals(4, placements.values.sum())
    }

    @Test
    fun `remains feasible until all specified troops are placed`() {
        val plan = JeffreyRandomDraftPlan(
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

            assertTrue(plan.isFeasible(session))
            assertTrue(plan.createAction(session, Random(index)) is GameAction.AdjustDraftTroops)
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
        assertFalse(plan.isFeasible(completedSession))
    }
}
