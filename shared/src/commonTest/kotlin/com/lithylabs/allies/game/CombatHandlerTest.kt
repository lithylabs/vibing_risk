package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import kotlin.random.*
import kotlin.test.*

class CombatHandlerTest {
    @Test
    fun `twenty attackers against ten defenders caps strong odds at guaranteed win`() {
        val odds = CombatHandler.getOdds(attackerTotal = 20, defenderTotal = 10)

        assertEquals(100.0, odds.percentWin)
        assertTrue(odds.lowAttackerLoss in 3.5..4.5)
        assertTrue(odds.highAttackerLoss in 12.5..13.5)
        assertEquals(10.0, odds.lowDefenderLoss)
        assertEquals(10.0, odds.highDefenderLoss)
    }

    @Test
    fun `result keeps losses within legal troop bounds`() {
        repeat(100) { index ->
            val result = CombatHandler.getResult(
                attackerTotal = 20,
                defenderTotal = 10,
                random = Random(index),
            )

            assertTrue(result.randomRoll in 0.0..100.0)
            assertTrue(result.attackerLosses in 0..20)
            assertTrue(result.defenderLosses in 0..10)
        }
    }

    @Test
    fun `defender win leaves at least one defender troop`() {
        repeat(100) { index ->
            val result = CombatHandler.getResult(
                attackerTotal = 1,
                defenderTotal = 10,
                random = Random(index),
            )

            if (!result.attackerWon) {
                assertTrue(result.defenderLosses < 10)
            }
        }
    }
}
