package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.logic.CombatHandler.getOdds
import com.lithylabs.allies.shared.feature.game.domain.logic.CombatHandler.getResult
import kotlin.math.*
import kotlin.random.*

/**
 * Estimated combat odds for an attack.
 *
 * [percentWin] is expressed as a percentage from `0.0` to `100.0`. Formula
 * estimates below `10.0` are treated as `0.0`, and estimates above `90.0` are
 * treated as `100.0`. Loss ranges are estimated as `mean - 1 standard deviation`
 * through `mean + 1 standard deviation`, clamped to legal troop-loss bounds.
 */
data class CombatOdds(
    val percentWin: Double,
    val lowAttackerLoss: Double,
    val highAttackerLoss: Double,
    val lowDefenderLoss: Double,
    val highDefenderLoss: Double,
)

/**
 * Concrete sampled result for a resolved attack.
 *
 * [winRoll] is the `0.0..100.0` roll used to decide whether the attacker won.
 * [lossRoll] is a separate `0.0..<1.0` roll used to sample whole troop losses
 * linearly inside the relevant estimated loss range.
 */
data class CombatResult(
    val percentWin: Double,
    val winRoll: Double,
    val lossRoll: Double,
    val attackerWon: Boolean,
    val attackerLosses: Int,
    val defenderLosses: Int,
)

/**
 * Formula-based Risk-style combat estimator and resolver.
 *
 * `attackerTotal` means troops available to attack, not the total troops in the
 * attacking country. Callers that store a required troop behind in the source
 * country should pass `sourceTroops - 1`.
 *
 * This handler intentionally does not simulate dice rolls. It uses a capped
 * logistic win-percent estimate plus mean/std troop-loss estimates, then samples
 * results from those estimates.
 */
object CombatHandler {
    private const val WIN_CURVE = 1.07
    private const val DEFENDER_WEIGHT = 0.92
    private const val ATTACKER_LOSS_PER_DEFENDER = 0.8534143725420091
    private const val DEFENDER_LOSS_PER_ATTACKER = 1.171763720150817
    private const val ATTACKER_STD_PER_SQRT_DEFENDER = 1.4472588416283954
    private const val DEFENDER_STD_PER_SQRT_ATTACKER = 1.835719336190474
    private const val MIN_WIN_PERCENT = 10.0
    private const val MAX_WIN_PERCENT = 90.0

    /**
     * Returns deterministic estimated odds for [attackerTotal] attacking troops
     * against [defenderTotal] defending troops.
     *
     * The returned loss ranges are decimal estimates. Use [getResult] when a
     * concrete whole-troop combat result is needed.
     */
    fun getOdds(
        attackerTotal: Int,
        defenderTotal: Int,
    ): CombatOdds {
        require(attackerTotal > 0) { "Attacker must have at least one troop available to attack." }
        require(defenderTotal > 0) { "Defender must have at least one troop." }

        val percentWin = calcWinPercent(attackerTotal, defenderTotal)
        return calcTroopLoss(attackerTotal, defenderTotal, percentWin)
    }

    /**
     * Resolves a concrete attack result using [getOdds].
     *
     * A `0.0..100.0` roll decides the winner by comparing it to the capped
     * `percentWin`. The winning side's opponent loses all troops, and the
     * winning side's losses are sampled linearly from its estimated loss range.
     */
    fun getResult(
        attackerTotal: Int,
        defenderTotal: Int,
        random: Random = Random.Default,
    ): CombatResult {
        val odds = getOdds(attackerTotal, defenderTotal)
        val roll = random.nextDouble(0.0, 100.0)
        val troopLossRoll = random.nextDouble()
        val attackerWon = roll <= odds.percentWin

        val attackerLosses = if (attackerWon) {
            sampleLoss(odds.lowAttackerLoss, odds.highAttackerLoss, attackerTotal, troopLossRoll)
        } else {
            attackerTotal
        }
        val defenderLosses = if (attackerWon) {
            defenderTotal
        } else {
            sampleLoss(odds.lowDefenderLoss, odds.highDefenderLoss, defenderTotal - 1, troopLossRoll)
        }

        return CombatResult(
            percentWin = odds.percentWin,
            winRoll = roll,
            lossRoll = troopLossRoll,
            attackerWon = attackerWon,
            attackerLosses = attackerLosses,
            defenderLosses = defenderLosses,
        )
    }

    private fun calcWinPercent(
        attackerTotal: Int,
        defenderTotal: Int,
    ): Double {
        val exponent = -WIN_CURVE * (attackerTotal - DEFENDER_WEIGHT * defenderTotal) / sqrt(defenderTotal.toDouble())
        val estimatedPercentWin = 100.0 / (1.0 + exp(exponent))
        return when {
            estimatedPercentWin < MIN_WIN_PERCENT -> 0.0
            estimatedPercentWin > MAX_WIN_PERCENT -> 100.0
            else -> estimatedPercentWin
        }
    }

    private fun calcTroopLoss(
        attackerTotal: Int,
        defenderTotal: Int,
        percentWin: Double,
    ): CombatOdds {
        val winProbability = percentWin / 100.0

        val attackerLossIfWin = min(attackerTotal.toDouble(), ATTACKER_LOSS_PER_DEFENDER * defenderTotal)
        val attackerLossIfLose = attackerTotal.toDouble()
        val attackerMean = winProbability * attackerLossIfWin + (1.0 - winProbability) * attackerLossIfLose
        val attackerStdIfWin = ATTACKER_STD_PER_SQRT_DEFENDER * sqrt(defenderTotal.toDouble())
        val attackerStd = sqrt(
            winProbability * (
                attackerStdIfWin * attackerStdIfWin +
                    (attackerLossIfWin - attackerMean) * (attackerLossIfWin - attackerMean)
                ) +
                (1.0 - winProbability) * (attackerLossIfLose - attackerMean) * (attackerLossIfLose - attackerMean),
        )

        val defenderLossIfWin = defenderTotal.toDouble()
        val defenderLossIfLose = min(defenderTotal.toDouble(), DEFENDER_LOSS_PER_ATTACKER * attackerTotal)
        val defenderMean = winProbability * defenderLossIfWin + (1.0 - winProbability) * defenderLossIfLose
        val defenderStdIfLose = DEFENDER_STD_PER_SQRT_ATTACKER * sqrt(attackerTotal.toDouble())
        val defenderStd = sqrt(
            winProbability * (defenderLossIfWin - defenderMean) * (defenderLossIfWin - defenderMean) +
                (1.0 - winProbability) * (
                    defenderStdIfLose * defenderStdIfLose +
                        (defenderLossIfLose - defenderMean) * (defenderLossIfLose - defenderMean)
                    ),
        )

        return CombatOdds(
            percentWin = percentWin,
            lowAttackerLoss = clampLoss(attackerMean - attackerStd, attackerTotal),
            highAttackerLoss = clampLoss(attackerMean + attackerStd, attackerTotal),
            lowDefenderLoss = clampLoss(defenderMean - defenderStd, defenderTotal),
            highDefenderLoss = clampLoss(defenderMean + defenderStd, defenderTotal),
        )
    }

    private fun sampleLoss(
        lowLoss: Double,
        highLoss: Double,
        maxLoss: Int,
        lossRoll: Double,
    ): Int {
        val sampledLoss = lowLoss + lossRoll * (highLoss - lowLoss)
        return sampledLoss.roundToInt().coerceIn(0, maxLoss)
    }

    private fun clampLoss(
        loss: Double,
        maxLoss: Int,
    ): Double = min(max(loss, 0.0), maxLoss.toDouble())
}
