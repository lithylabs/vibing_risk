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

            assertTrue(result.winRoll in 0.0..100.0)
            assertTrue(result.lossRoll in 0.0..<1.0)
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

    @Test
    fun `result uses separate random roll for troop loss`() {
        val result = CombatHandler.getResult(
            attackerTotal = 20,
            defenderTotal = 10,
            random = DoubleSequenceRandom(0.0, 0.999),
        )

        assertTrue(result.attackerWon)
        assertEquals(0.0, result.winRoll)
        assertEquals(0.999, result.lossRoll)
        assertTrue(result.attackerLosses in 12..13)
    }
}

private class DoubleSequenceRandom(
    vararg values: Double,
) : Random() {
    private val values = values.toList()
    private var index = 0

    override fun nextBits(bitCount: Int): Int =
        error("DoubleSequenceRandom only supports nextDouble.")

    override fun nextDouble(): Double =
        values.getOrElse(index++) { error("No random double at index ${index - 1}.") }
}
