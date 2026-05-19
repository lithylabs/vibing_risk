package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class JeffreyAttackRandomlyGoalTest {
    @Test
    fun `random attack objective has fallback strength`() {
        val objective = JeffreyRandomAttackObjective(candidateAttacks = listOf(legalAttack("a", "b")))
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(legalAttack("a", "b")),
        )

        assertNotNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `creates random attack objective when legal attacks are available`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(legalAttack("a", "b")),
        )

        val objective = JeffreyAttackRandomlyGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyRandomAttackObjective)
    }

    @Test
    fun `random attack objective is not selectable outside attack phase`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            legalAttacks = mutableListOf(legalAttack("a", "b")),
        )

        val objective = JeffreyAttackRandomlyGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyRandomAttackObjective)
        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `creates inactive objective when no legal attacks are available`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(),
        )

        val objective = JeffreyAttackRandomlyGoal.createObjectives(session).single()

        assertEquals("RandomAttack", objective.commentName)
        assertEquals("no legal attacks", objective.statusReason)
        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `random attack objective emits attack action from legal candidates`() {
        val firstAttack = legalAttack("a", "b")
        val secondAttack = legalAttack("c", "d")
        val session = testSession(
            phase = TurnPhase.Attack,
            nextActionIndex = 7,
            legalAttacks = mutableListOf(firstAttack, secondAttack),
        )
        val objective = JeffreyRandomAttackObjective(candidateAttacks = listOf(firstAttack, secondAttack))

        val action = objective.createAttackAction(session, Random(1))

        assertTrue(action is GameAction.AttackCountry)
        assertEquals(7, action.actionIndex)
        assertTrue(
            action.attackerCountry to action.defenderCountry in setOf(
                firstAttack.attackerCountry to firstAttack.defenderCountry,
                secondAttack.attackerCountry to secondAttack.defenderCountry,
            )
        )
    }

    @Test
    fun `random attack objective is not selectable when original candidates are no longer legal`() {
        val originalAttack = legalAttack("a", "b")
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(legalAttack("c", "d")),
        )
        val objective = JeffreyRandomAttackObjective(candidateAttacks = listOf(originalAttack))

        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `random attack objective is not selectable after attack limit`() {
        val attack = legalAttack("a", "b")
        val session = testSession(
            phase = TurnPhase.Attack,
            attackActionsThisTurn = 3,
            legalAttacks = mutableListOf(attack),
        )
        val objective = JeffreyRandomAttackObjective(candidateAttacks = listOf(attack))

        assertNull(objective.createAttackAction(session, Random(1)))
    }

    private fun testSession(
        phase: TurnPhase,
        nextActionIndex: Int = 0,
        attackActionsThisTurn: Int = 0,
        legalAttacks: MutableList<AiLegalAttack>,
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = phase,
                nextActionIndex = nextActionIndex,
                attackActionsThisTurn = attackActionsThisTurn,
                legalAttacks = legalAttacks,
            ),
        )

    private fun legalAttack(
        attackerCountry: String,
        defenderCountry: String,
    ): AiLegalAttack =
        AiLegalAttack(
            attackerCountry = attackerCountry,
            defenderCountry = defenderCountry,
            attackerTroops = 3,
            defenderTroops = 1,
            defenderPlayerId = "1",
        )
}
