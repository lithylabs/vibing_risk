package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.test.*

class JeffreyDraftRandomlyGoalTest {
    @Test
    fun `analyzer creates goal during draft when troops and owned countries are available`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 2,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a")),
            ),
        )

        val plan = JeffreyDraftRandomlyGoal.createPlan(session)

        assertTrue(plan is JeffreyRandomDraftPlan)
    }

    @Test
    fun `does not create plan when no draft troops remain`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 0,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a", "b")),
            ),
        )

        val plan = JeffreyDraftRandomlyGoal.createPlan(session)

        assertNull(plan)
    }
}
