package com.lithylabs.allies.shared.feature.game.domain.logic

import kotlin.random.*

data class CombatOdds(
    val percentWin: Double,
)

data class CombatResult(
    val percentWin: Double,
    val attackerWon: Boolean,
    val attackerLosses: Int,
    val defenderLosses: Int,
)

/**
 * Risk dice combat resolver.
 *
 * `attackerTotal` is troops available to attack, excluding the one troop that
 * must remain in the source country. A single call resolves the full battle
 * until the defender is eliminated or the attacker has no attacking troops.
 */
object CombatHandler {
    private val roundTransitions = mutableMapOf<Pair<Int, Int>, List<RoundTransition>>()

    fun getOdds(
        attackerTotal: Int,
        defenderTotal: Int,
    ): CombatOdds {
        require(attackerTotal > 0) { "Attacker must have at least one troop available to attack." }
        require(defenderTotal > 0) { "Defender must have at least one troop." }

        return CombatOdds(
            percentWin = attackerWinProbability(attackerTotal, defenderTotal) * 100.0,
        )
    }

    fun getResult(
        attackerTotal: Int,
        defenderTotal: Int,
        random: Random = Random.Default,
    ): CombatResult {
        val odds = getOdds(attackerTotal, defenderTotal)
        var attackers = attackerTotal
        var defenders = defenderTotal

        while (attackers > 0 && defenders > 0) {
            val result = rollRound(
                attackerDice = minOf(MAX_ATTACKER_DICE, attackers),
                defenderDice = minOf(MAX_DEFENDER_DICE, defenders),
                random = random,
            )
            attackers -= result.attackerLosses
            defenders -= result.defenderLosses
        }

        return CombatResult(
            percentWin = odds.percentWin,
            attackerWon = defenders == 0,
            attackerLosses = attackerTotal - attackers,
            defenderLosses = defenderTotal - defenders,
        )
    }

    private fun attackerWinProbability(
        attackerTotal: Int,
        defenderTotal: Int,
        memo: MutableMap<Pair<Int, Int>, Double> = mutableMapOf(),
    ): Double {
        if (defenderTotal == 0) return 1.0
        if (attackerTotal == 0) return 0.0

        val key = attackerTotal to defenderTotal
        memo[key]?.let { return it }

        val attackerDice = minOf(MAX_ATTACKER_DICE, attackerTotal)
        val defenderDice = minOf(MAX_DEFENDER_DICE, defenderTotal)
        val probability = roundTransitionProbabilities(attackerDice, defenderDice).sumOf { transition ->
            transition.probability * attackerWinProbability(
                attackerTotal = attackerTotal - transition.attackerLosses,
                defenderTotal = defenderTotal - transition.defenderLosses,
                memo = memo,
            )
        }
        memo[key] = probability
        return probability
    }

    private fun roundTransitionProbabilities(
        attackerDice: Int,
        defenderDice: Int,
    ): List<RoundTransition> =
        roundTransitions.getOrPut(attackerDice to defenderDice) {
            val outcomes = mutableMapOf<Pair<Int, Int>, Int>()
            diceRolls(attackerDice).forEach { attackerRolls ->
                diceRolls(defenderDice).forEach { defenderRolls ->
                    val result = compareRolls(attackerRolls, defenderRolls)
                    val key = result.attackerLosses to result.defenderLosses
                    outcomes[key] = outcomes.getOrElse(key) { 0 } + 1
                }
            }
            val totalOutcomes = outcomes.values.sum().toDouble()
            outcomes.map { (losses, count) ->
                RoundTransition(
                    attackerLosses = losses.first,
                    defenderLosses = losses.second,
                    probability = count / totalOutcomes,
                )
            }
        }

    private fun rollRound(
        attackerDice: Int,
        defenderDice: Int,
        random: Random,
    ): RoundLosses {
        val attackerRolls = List(attackerDice) { random.nextInt(1, DIE_SIDES + 1) }
        val defenderRolls = List(defenderDice) { random.nextInt(1, DIE_SIDES + 1) }
        return compareRolls(attackerRolls, defenderRolls)
    }

    private fun compareRolls(
        attackerRolls: List<Int>,
        defenderRolls: List<Int>,
    ): RoundLosses {
        val attackerSorted = attackerRolls.sortedDescending()
        val defenderSorted = defenderRolls.sortedDescending()
        var attackerLosses = 0
        var defenderLosses = 0

        repeat(minOf(attackerSorted.size, defenderSorted.size)) { index ->
            if (attackerSorted[index] > defenderSorted[index]) {
                defenderLosses += 1
            } else {
                attackerLosses += 1
            }
        }
        return RoundLosses(attackerLosses, defenderLosses)
    }

    private fun diceRolls(count: Int): List<List<Int>> {
        var rolls = listOf(emptyList<Int>())
        repeat(count) {
            rolls = rolls.flatMap { prefix ->
                (1..DIE_SIDES).map { value -> prefix + value }
            }
        }
        return rolls
    }

    private data class RoundLosses(
        val attackerLosses: Int,
        val defenderLosses: Int,
    )

    private data class RoundTransition(
        val attackerLosses: Int,
        val defenderLosses: Int,
        val probability: Double,
    )

    private const val DIE_SIDES = 6
    private const val MAX_ATTACKER_DICE = 3
    private const val MAX_DEFENDER_DICE = 2
}
