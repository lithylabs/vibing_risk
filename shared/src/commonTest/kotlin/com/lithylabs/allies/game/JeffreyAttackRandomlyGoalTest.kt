package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class JeffreyAttackRandomlyGoalTest {
    @Test
    fun `random attack plan has fallback strength`() {
        val plan = JeffreyRandomAttackPlan(candidateAttacks = listOf(legalAttack("a", "b")))

        assertEquals(0, plan.strength)
    }

    @Test
    fun `creates random attack plan during attack when legal attacks are available`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(legalAttack("a", "b")),
        )

        val plan = JeffreyAttackRandomlyGoal.createPlan(session)

        assertTrue(plan is JeffreyRandomAttackPlan)
    }

    @Test
    fun `does not create plan outside attack phase`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            legalAttacks = mutableListOf(legalAttack("a", "b")),
        )

        val plan = JeffreyAttackRandomlyGoal.createPlan(session)

        assertNull(plan)
    }

    @Test
    fun `does not create plan when no legal attacks are available`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(),
        )

        val plan = JeffreyAttackRandomlyGoal.createPlan(session)

        assertNull(plan)
    }

    @Test
    fun `random attack plan emits attack action from legal candidates`() {
        val firstAttack = legalAttack("a", "b")
        val secondAttack = legalAttack("c", "d")
        val session = testSession(
            phase = TurnPhase.Attack,
            nextActionIndex = 7,
            legalAttacks = mutableListOf(firstAttack, secondAttack),
        )
        val plan = JeffreyRandomAttackPlan(candidateAttacks = listOf(firstAttack, secondAttack))

        val action = plan.createAction(session, Random(1))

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
    fun `random attack plan is infeasible when original candidates are no longer legal`() {
        val originalAttack = legalAttack("a", "b")
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(legalAttack("c", "d")),
        )
        val plan = JeffreyRandomAttackPlan(candidateAttacks = listOf(originalAttack))

        assertFalse(plan.isFeasible(session))
    }

    @Test
    fun `random attack plan is infeasible after attack limit`() {
        val attack = legalAttack("a", "b")
        val session = testSession(
            phase = TurnPhase.Attack,
            attackActionsThisTurn = 3,
            legalAttacks = mutableListOf(attack),
        )
        val plan = JeffreyRandomAttackPlan(candidateAttacks = listOf(attack))

        assertFalse(plan.isFeasible(session))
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
