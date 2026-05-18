package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class JeffreyGetCardGoalTest {
    @Test
    fun `prefers target that needs no draft before one troop defender that needs draft`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 3, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 6, defenderTroops = 2),
            ),
        )

        val objective = JeffreyGetCardGoal.createObjective(session)

        assertTrue(objective is JeffreyGetCardObjective)
        val action = objective.createAttackAction(session, Random(1))
        assertTrue(action is GameAction.AttackCountry)
        assertEquals("c", action.attackerCountry)
        assertEquals("d", action.defenderCountry)
    }

    @Test
    fun `draft action places all needed troops for selected one troop target`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 3,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 2, defenderTroops = 1),
            ),
        )

        val objective = JeffreyGetCardGoal.createObjective(session)

        assertTrue(objective is JeffreyGetCardObjective)
        val action = objective.createDraftAction(session, Random(1))
        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("a", action.country)
        assertEquals(2, action.numberTroops)
        assertEquals("0", action.playerId)
    }

    @Test
    fun `does not create draft objective when target needs more troops than available`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 2, defenderTroops = 2),
            ),
        )

        assertNull(JeffreyGetCardGoal.createObjective(session))
    }

    @Test
    fun `attack objective is not selectable until selected target has required troops`() {
        val target = JeffreyGetCardTarget(
            attackerCountry = "a",
            defenderCountry = "b",
            defenderTroops = 1,
            attackerTroops = 2,
            requiredAttackerTroops = 4,
        )
        val objective = JeffreyGetCardObjective(target)
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 3, defenderTroops = 1),
            ),
        )

        assertEquals(-1, objective.getPhaseStrength(session))
    }

    private fun testSession(
        phase: TurnPhase,
        draftTroopsRemaining: Int = 0,
        legalAttacks: MutableList<AiLegalAttack>,
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = phase,
                nextActionIndex = 7,
                draftTroopsRemaining = draftTroopsRemaining,
                legalAttacks = legalAttacks,
            ),
        )

    private fun legalAttack(
        attackerCountry: String,
        defenderCountry: String,
        attackerTroops: Int,
        defenderTroops: Int,
    ): AiLegalAttack =
        AiLegalAttack(
            attackerCountry = attackerCountry,
            defenderCountry = defenderCountry,
            attackerTroops = attackerTroops,
            defenderTroops = defenderTroops,
            defenderPlayerId = "1",
        )
}
