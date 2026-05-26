package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

object JeffreyGetCardTargets {
    const val MIN_ATTACK_WIN_PROBABILITY = 0.50
    const val TARGET_DRAFT_WIN_PROBABILITY = 0.80

    fun targets(session: JeffreyAiSession): List<JeffreyGetCardTarget> =
        session.context.legalAttacks
            .map(::target)
            .sortedWith(attackComparator())

    fun attackTargets(session: JeffreyAiSession): List<JeffreyGetCardTarget> =
        targets(session)
            .filter { target -> target.currentWinProbability(session) >= MIN_ATTACK_WIN_PROBABILITY }

    fun draftTargets(session: JeffreyAiSession): List<JeffreyGetCardTarget> {
        val draftTroops = if (session.context.phase == TurnPhase.Draft) {
            session.context.draftTroopsRemaining
        } else {
            0
        }
        val possibleTradeTroops = draftTroops + session.context.cardResourceGain
        return targets(session)
            .filter { target ->
                target.winProbabilityWithAttackerTroops(target.attackerTroops + possibleTradeTroops) >= TARGET_DRAFT_WIN_PROBABILITY
            }
            .sortedWith(
                compareByDescending<JeffreyGetCardTarget> { target ->
                    target.winProbabilityWithAttackerTroops(target.attackerTroops + draftTroops)
                }
                    .thenByDescending { target -> target.currentWinProbability }
                    .thenBy(JeffreyGetCardTarget::defenderTroops)
                    .thenByDescending(JeffreyGetCardTarget::attackerTroops)
                    .thenBy(JeffreyGetCardTarget::attackerCountry)
                    .thenBy(JeffreyGetCardTarget::defenderCountry)
            )
    }

    fun target(attack: AiLegalAttack): JeffreyGetCardTarget =
        JeffreyGetCardTarget(
            attackerCountry = attack.attackerCountry,
            defenderCountry = attack.defenderCountry,
            attackerTroops = attack.attackerTroops,
            defenderTroops = attack.defenderTroops,
            currentWinProbability = winProbability(
                attackerTroops = attack.attackerTroops,
                defenderTroops = attack.defenderTroops,
            ),
        )

    fun winProbability(
        attackerTroops: Int,
        defenderTroops: Int,
    ): Double {
        val availableAttackers = attackerTroops - 1
        return if (availableAttackers > 0 && defenderTroops > 0) {
            CombatHandler.getOdds(
                attackerTotal = availableAttackers,
                defenderTotal = defenderTroops,
            ).percentWin / 100.0
        } else {
            0.0
        }
    }

    fun attackerTroopsForProbability(
        defenderTroops: Int,
        targetProbability: Double,
    ): Int =
        (MIN_ATTACKER_COUNTRY_TROOPS..MAX_ATTACKER_COUNTRY_TROOPS_TO_CHECK)
            .firstOrNull { attackerTroops ->
                winProbability(
                    attackerTroops = attackerTroops,
                    defenderTroops = defenderTroops,
                ) >= targetProbability
            }
            ?: MAX_ATTACKER_COUNTRY_TROOPS_TO_CHECK

    private fun attackComparator(): Comparator<JeffreyGetCardTarget> =
        compareByDescending<JeffreyGetCardTarget> { target -> target.currentWinProbability }
            .thenBy(JeffreyGetCardTarget::defenderTroops)
            .thenByDescending(JeffreyGetCardTarget::attackerTroops)
            .thenBy(JeffreyGetCardTarget::attackerCountry)
            .thenBy(JeffreyGetCardTarget::defenderCountry)

    private const val MIN_ATTACKER_COUNTRY_TROOPS = 2
    private const val MAX_ATTACKER_COUNTRY_TROOPS_TO_CHECK = 50
}

data class JeffreyGetCardTarget(
    val attackerCountry: String,
    val defenderCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
    val currentWinProbability: Double,
) {
    fun currentTargetAttack(session: JeffreyAiSession): AiLegalAttack? =
        session.context.legalAttacks.firstOrNull { attack ->
            attack.attackerCountry == attackerCountry &&
                attack.defenderCountry == defenderCountry
        }

    fun currentWinProbability(session: JeffreyAiSession): Double =
        currentTargetAttack(session)?.let { attack ->
            JeffreyGetCardTargets.winProbability(
                attackerTroops = attack.attackerTroops,
                defenderTroops = attack.defenderTroops,
            )
        } ?: currentWinProbability

    fun winProbabilityWithAttackerTroops(attackerTroops: Int): Double =
        JeffreyGetCardTargets.winProbability(
            attackerTroops = attackerTroops,
            defenderTroops = defenderTroops,
        )
}
