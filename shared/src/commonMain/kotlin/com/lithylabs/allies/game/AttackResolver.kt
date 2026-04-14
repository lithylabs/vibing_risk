package com.lithylabs.allies.game

import kotlin.math.*
import kotlin.random.*

data class AttackResolverConfig(
    val guaranteedWinRatio: Double = 2.0,
    val guaranteedLossRatio: Double = 0.5,
    val winCurve: Double = 1.25,
    val dominantWinnerLossRate: Double = 0.5,
    val maxWinnerLossRate: Double = 0.95,
    val lossCurve: Double = 1.0,
    val lossSpread: Double = 0.18,
)

object AttackResolver {
    fun resolve(
        actionIndex: Int,
        attackerCountry: String,
        defenderCountry: String,
        attackerTroops: Int,
        defenderTroops: Int,
        random: Random,
        config: AttackResolverConfig = AttackResolverConfig(),
    ): GameAction.AttackCountry {
        require(attackerTroops > 1) { "Attacker must have at least two troops." }
        require(defenderTroops > 0) { "Defender must have at least one troop." }

        val availableAttackers = attackerTroops - 1
        val combatTroops = min(availableAttackers, floor(defenderTroops * config.guaranteedWinRatio).toInt())
        val ratio = combatTroops.toDouble() / defenderTroops.toDouble()
        val winProbability = winProbability(ratio, config)
        val randomRoll = random.nextDouble()
        val conquered = winProbability >= 1.0 || (winProbability > 0.0 && randomRoll < winProbability)

        return if (conquered) {
            val attackerLosses = sampleWinnerLosses(
                winnerTroops = combatTroops,
                losingTroops = defenderTroops,
                winnerAdvantageRatio = ratio,
                random = random,
                config = config,
            )
            GameAction.AttackCountry(
                actionIndex = actionIndex,
                attackerCountry = attackerCountry,
                defenderCountry = defenderCountry,
                attackerTroops = attackerTroops,
                defenderTroops = defenderTroops,
                availableAttackers = availableAttackers,
                combatTroops = combatTroops,
                winProbability = winProbability,
                randomRoll = randomRoll,
                attackerLosses = attackerLosses,
                defenderLosses = defenderTroops,
                conquered = true,
                movedTroops = attackerTroops - attackerLosses - 1,
            )
        } else {
            val defenderLosses = sampleWinnerLosses(
                winnerTroops = defenderTroops,
                losingTroops = combatTroops,
                winnerAdvantageRatio = defenderTroops.toDouble() / combatTroops.toDouble(),
                random = random,
                config = config,
            )
            GameAction.AttackCountry(
                actionIndex = actionIndex,
                attackerCountry = attackerCountry,
                defenderCountry = defenderCountry,
                attackerTroops = attackerTroops,
                defenderTroops = defenderTroops,
                availableAttackers = availableAttackers,
                combatTroops = combatTroops,
                winProbability = winProbability,
                randomRoll = randomRoll,
                attackerLosses = combatTroops,
                defenderLosses = defenderLosses,
                conquered = false,
                movedTroops = 0,
            )
        }
    }

    fun winProbability(
        ratio: Double,
        config: AttackResolverConfig = AttackResolverConfig(),
    ): Double {
        if (ratio >= config.guaranteedWinRatio) return 1.0
        if (ratio <= config.guaranteedLossRatio) return 0.0

        val normalized = ((ratio - config.guaranteedLossRatio) / (config.guaranteedWinRatio - config.guaranteedLossRatio))
            .coerceIn(0.0, 1.0)
        return normalized.pow(config.winCurve)
    }

    private fun sampleWinnerLosses(
        winnerTroops: Int,
        losingTroops: Int,
        winnerAdvantageRatio: Double,
        random: Random,
        config: AttackResolverConfig,
    ): Int {
        if (winnerTroops <= 1) return 0

        val normalizedAdvantage = ((winnerAdvantageRatio.coerceAtMost(config.guaranteedWinRatio) - config.guaranteedLossRatio) /
            (config.guaranteedWinRatio - config.guaranteedLossRatio))
            .coerceIn(0.0, 1.0)
        val lossRate = config.dominantWinnerLossRate +
            (config.maxWinnerLossRate - config.dominantWinnerLossRate) *
            (1.0 - normalizedAdvantage).pow(config.lossCurve)
        val mean = losingTroops * lossRate
        val standardDeviation = max(0.1, losingTroops * config.lossSpread)
        return (mean + random.nextGaussian() * standardDeviation)
            .roundToInt()
            .coerceIn(0, winnerTroops - 1)
    }

    private fun Random.nextGaussian(): Double {
        val u1 = nextDouble().coerceAtLeast(Double.MIN_VALUE)
        val u2 = nextDouble()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
    }
}
