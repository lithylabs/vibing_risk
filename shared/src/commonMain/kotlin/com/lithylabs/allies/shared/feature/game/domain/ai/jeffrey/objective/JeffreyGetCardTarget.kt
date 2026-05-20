package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

object JeffreyCheapCaptureTargets {
    val CHEAP_DEFENDER_TROOPS = 1..2

    fun targets(session: JeffreyAiSession): List<JeffreyGetCardTarget> {
        val draftTroopsRemaining = if (session.context.phase == TurnPhase.Draft) {
            session.context.draftTroopsRemaining
        } else {
            0
        }
        return session.context.legalAttacks
            .asSequence()
            .filter { attack -> attack.defenderTroops in CHEAP_DEFENDER_TROOPS }
            .map { attack ->
                JeffreyGetCardTarget(
                    attackerCountry = attack.attackerCountry,
                    defenderCountry = attack.defenderCountry,
                    defenderTroops = attack.defenderTroops,
                    attackerTroops = attack.attackerTroops,
                    requiredAttackerTroops = requiredAttackerTroops(attack.defenderTroops),
                    isInsidePickedContinent = attack.defenderCountry in session.context.pickedContinentCountryIds,
                )
            }
            .filter { target -> target.draftNeeded <= draftTroopsRemaining }
            .sortedWith(
                compareBy<JeffreyGetCardTarget>(
                    JeffreyGetCardTarget::defenderTroops,
                    JeffreyGetCardTarget::draftNeeded,
                    { target -> -target.attackerTroops },
                    { target -> target.attackerCountry },
                    { target -> target.defenderCountry },
                )
            )
            .toList()
    }

    fun requiredAttackerTroops(defenderTroops: Int): Int =
        when (defenderTroops) {
            1 -> REQUIRED_ATTACKERS_FOR_ONE_TROOP
            2 -> REQUIRED_ATTACKERS_FOR_TWO_TROOPS
            else -> Int.MAX_VALUE
        }

    private const val REQUIRED_ATTACKERS_FOR_ONE_TROOP = 4
    private const val REQUIRED_ATTACKERS_FOR_TWO_TROOPS = 6
}

data class JeffreyGetCardTarget(
    val attackerCountry: String,
    val defenderCountry: String,
    val defenderTroops: Int,
    val attackerTroops: Int,
    val requiredAttackerTroops: Int,
    val isInsidePickedContinent: Boolean = false,
) {
    val draftNeeded: Int =
        (requiredAttackerTroops - attackerTroops).coerceAtLeast(0)
}

fun JeffreyGetCardTarget.isAvailableForCurrentPhase(session: JeffreyAiSession): Boolean =
    when (session.context.phase) {
        TurnPhase.Draft -> draftNeeded(session) in 1..session.context.draftTroopsRemaining
        TurnPhase.Attack -> isReadyToAttack(session)
        TurnPhase.Fortify -> false
    }

fun JeffreyGetCardTarget.isCandidateForCurrentPhase(session: JeffreyAiSession): Boolean =
    when (session.context.phase) {
        TurnPhase.Draft -> draftNeeded(session) <= session.context.draftTroopsRemaining
        TurnPhase.Attack -> isReadyToAttack(session)
        TurnPhase.Fortify -> false
    }

fun JeffreyGetCardTarget.isReadyToAttack(session: JeffreyAiSession): Boolean =
    currentTargetAttack(session)?.let { attack ->
        attack.attackerTroops >= requiredAttackerTroops
    } == true

fun JeffreyGetCardTarget.draftNeeded(session: JeffreyAiSession): Int {
    val attackerTroops = currentTargetAttack(session)?.attackerTroops ?: attackerTroops
    return (requiredAttackerTroops - attackerTroops).coerceAtLeast(0)
}

fun JeffreyGetCardTarget.currentTargetAttack(session: JeffreyAiSession): AiLegalAttack? =
    session.context.legalAttacks.firstOrNull { attack ->
        attack.attackerCountry == attackerCountry &&
            attack.defenderCountry == defenderCountry &&
            attack.defenderTroops == defenderTroops
    }
