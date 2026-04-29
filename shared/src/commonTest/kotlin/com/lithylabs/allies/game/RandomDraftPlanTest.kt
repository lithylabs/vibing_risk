package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class RandomDraftPlanTest {
    @Test
    fun `does not place more than calculated cap in any country`() {
        val plan = RandomDraftPlan(
            totalTroops = 20,
            candidateCountries = listOf("a", "b", "c", "d"),
        )
        val context = JeffreyContext(
            phase = TurnPhase.Draft,
            nextActionIndex = 0,
            draftTroopsRemaining = 20,
            ownedCountries = listOf("a", "b", "c", "d"),
        )
        val placements = mutableMapOf<String, Int>()

        repeat(20) {
            assertTrue(plan.isFeasible(context))
            val action = plan.createAction(context, Random(1 + it))
            assertTrue(action is GameAction.AdjustDraftTroops)
            placements[action.country] = (placements[action.country] ?: 0) + action.numberTroops
        }

        assertFalse(plan.isFeasible(context))
        assertTrue(placements.values.all { placedTroops -> placedTroops <= 6 })
        assertEquals(20, placements.values.sum())
    }

    @Test
    fun `uses minimum cap of three troops per country for small drafts`() {
        val plan = RandomDraftPlan(
            totalTroops = 4,
            candidateCountries = listOf("a", "b", "c", "d"),
        )
        val context = JeffreyContext(
            phase = TurnPhase.Draft,
            nextActionIndex = 0,
            draftTroopsRemaining = 4,
            ownedCountries = listOf("a", "b", "c", "d"),
        )
        val placements = mutableMapOf<String, Int>()

        repeat(4) {
            assertTrue(plan.isFeasible(context))
            val action = plan.createAction(context, Random(4 + it))
            assertTrue(action is GameAction.AdjustDraftTroops)
            placements[action.country] = (placements[action.country] ?: 0) + action.numberTroops
        }

        assertFalse(plan.isFeasible(context))
        assertTrue(placements.values.all { placedTroops -> placedTroops <= 3 })
        assertEquals(4, placements.values.sum())
    }

    @Test
    fun `remains feasible until all specified troops are placed`() {
        val plan = RandomDraftPlan(
            totalTroops = 3,
            candidateCountries = listOf("a", "b"),
        )

        (3 downTo 1).forEachIndexed { index, remainingTroops ->
            val context = JeffreyContext(
                phase = TurnPhase.Draft,
                nextActionIndex = index,
                draftTroopsRemaining = remainingTroops,
                ownedCountries = listOf("a", "b"),
            )

            assertTrue(plan.isFeasible(context))
            assertTrue(plan.createAction(context, Random(index)) is GameAction.AdjustDraftTroops)
        }

        val completedContext = JeffreyContext(
            phase = TurnPhase.Draft,
            nextActionIndex = 3,
            draftTroopsRemaining = 0,
            ownedCountries = listOf("a", "b"),
        )
        assertFalse(plan.isFeasible(completedContext))
    }
}
