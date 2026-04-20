package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import kotlin.random.*
import kotlin.test.*

class AttackResolverTest {

    @Test
    fun `win probability is zero at half strength and one at double strength`() {
        assertEquals(0.0, AttackResolver.winProbability(0.5))
        assertEquals(1.0, AttackResolver.winProbability(2.0))
    }

    @Test
    fun `combat troops are capped at two times defender troops`() {
        val result = AttackResolver.resolve(
            actionIndex = 0,
            attackerCountry = "a",
            defenderCountry = "b",
            attackerTroops = 201,
            defenderTroops = 10,
            random = Random(1),
        )

        assertEquals(200, result.availableAttackers)
        assertEquals(20, result.combatTroops)
        assertEquals(1.0, result.winProbability)
        assertTrue(result.conquered)
    }

    @Test
    fun `twenty one attackers against ten defenders has expected loss distribution`() {
        val random = Random(1)
        val attackerLosses = List(1_000) { index ->
            AttackResolver.resolve(
                actionIndex = index,
                attackerCountry = "a",
                defenderCountry = "b",
                attackerTroops = 21,
                defenderTroops = 10,
                random = random,
            ).attackerLosses
        }

        assertEquals(5.0, attackerLosses.average(), absoluteTolerance = 0.25)
        assertTrue(attackerLosses.min() in 0..2)
        assertTrue(attackerLosses.max() in 8..12)
    }
}
