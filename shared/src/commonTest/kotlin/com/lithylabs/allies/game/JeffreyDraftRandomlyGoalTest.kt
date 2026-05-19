package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.test.*

class JeffreyDraftRandomlyGoalTest {
    @Test
    fun `analyzer creates objective during draft when troops and owned countries are available`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 2,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a")),
            ),
        )

        val objective = JeffreyDraftRandomlyGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyRandomDraftObjective)
    }

    @Test
    fun `creates inactive objective when no draft troops remain`() {
        val session = JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
                draftTroopsRemaining = 0,
                ownedCountriesByPlayer = mutableMapOf("0" to mutableListOf("a", "b")),
            ),
        )

        val objective = JeffreyDraftRandomlyGoal.createObjectives(session).single()

        assertEquals("RandomDraft", objective.commentName)
        assertEquals("no draft troops remaining", objective.statusReason)
        assertNull(objective.createDraftAction(session, kotlin.random.Random(1)))
    }
}
