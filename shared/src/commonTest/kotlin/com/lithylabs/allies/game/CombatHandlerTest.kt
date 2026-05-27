package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import kotlin.random.*
import kotlin.test.*

class CombatHandlerTest {
    @Test
    fun `one attacker against one defender uses exact risk dice odds`() {
        val odds = CombatHandler.getOdds(attackerTotal = 1, defenderTotal = 1)

        assertEquals(15.0 / 36.0 * 100.0, odds.percentWin, absoluteTolerance = 0.0000001)
    }

    @Test
    fun `defender wins tied dice`() {
        val result = CombatHandler.getResult(
            attackerTotal = 1,
            defenderTotal = 1,
            random = DiceSequenceRandom(6, 6),
        )

        assertFalse(result.attackerWon)
        assertEquals(1, result.attackerLosses)
        assertEquals(0, result.defenderLosses)
    }

    @Test
    fun `attacker wins when dice are higher`() {
        val result = CombatHandler.getResult(
            attackerTotal = 1,
            defenderTotal = 1,
            random = DiceSequenceRandom(6, 5),
        )

        assertTrue(result.attackerWon)
        assertEquals(0, result.attackerLosses)
        assertEquals(1, result.defenderLosses)
    }

    @Test
    fun `strong attacks are favored but not guaranteed`() {
        val odds = CombatHandler.getOdds(attackerTotal = 20, defenderTotal = 10)

        assertTrue(odds.percentWin in 90.0..<100.0)
    }

    @Test
    fun `result keeps losses within legal troop bounds`() {
        repeat(100) { index ->
            val result = CombatHandler.getResult(
                attackerTotal = 20,
                defenderTotal = 10,
                random = Random(index),
            )

            assertTrue(result.percentWin in 0.0..100.0)
            assertTrue(result.attackerLosses in 0..20)
            assertTrue(result.defenderLosses in 0..10)
            assertEquals(result.attackerWon, result.defenderLosses == 10)
        }
    }
}

private class DiceSequenceRandom(
    vararg values: Int,
) : Random() {
    private val values = values.toList()
    private var index = 0

    override fun nextBits(bitCount: Int): Int =
        error("DiceSequenceRandom only supports nextInt.")

    override fun nextInt(
        from: Int,
        until: Int,
    ): Int {
        val value = values.getOrElse(index++) { error("No die roll at index ${index - 1}.") }
        require(value in from..<until) { "Die roll $value is outside $from until $until." }
        return value
    }
}
