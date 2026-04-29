package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.test.*

class DraftRandomlyGoalTest {
    @Test
    fun `applies during draft when troops and owned countries are available`() {
        val context = JeffreyContext(
            phase = TurnPhase.Draft,
            nextActionIndex = 0,
            draftTroopsRemaining = 2,
            ownedCountries = listOf("a"),
        )

        assertTrue(DraftRandomlyGoal.isApplicable(context))
    }

    @Test
    fun `creates random draft plan from draft context`() {
        val context = JeffreyContext(
            phase = TurnPhase.Draft,
            nextActionIndex = 0,
            draftTroopsRemaining = 2,
            ownedCountries = listOf("a", "b"),
        )

        val plan = DraftRandomlyGoal.createPlan(context)

        assertTrue(plan is RandomDraftPlan)
    }
}
