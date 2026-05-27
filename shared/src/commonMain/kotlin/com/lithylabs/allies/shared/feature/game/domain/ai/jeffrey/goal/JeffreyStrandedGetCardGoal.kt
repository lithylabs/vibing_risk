package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Finds no-draft card attacks from owned troops that are disconnected from the picked continent.
 */
data object JeffreyStrandedGetCardGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    private val countryNetworkFinder = CountryNetworkFinder()

    override fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        action: GameAction?,
        mapConfig: MapConfig,
    ) {
        session.context.strandedGetCardTargets.clear()
        if (gameState.playerConquered) {
            return
        }
        val continentCountryIds = session.context.pickedContinentCountryIds
        if (continentCountryIds.isEmpty()) {
            return
        }

        val board = AttackBoard(
            countries = gameState.map.map { (countryId, country) ->
                countryId to AttackCountry(
                    countryId = countryId,
                    ownerId = country.ownerId,
                    troopCount = country.troopCount,
                )
            }.toMap(),
            connectedCountries = mapConfig.countries.associate { country ->
                country.id to country.connectedCountries.toSet()
            },
        )
        val ownedContinentCountryIds = continentCountryIds
            .filter { countryId -> gameState.map[countryId]?.ownerId == session.memory.playerId }
            .toSet()
        if (ownedContinentCountryIds.isEmpty()) {
            return
        }

        val continentNetwork = countryNetworkFinder.findContinentNetwork(
            seedCountryIds = ownedContinentCountryIds,
            ownerId = session.memory.playerId,
            board = board,
        )
        val failedTargetKeys = session.context.failedStrandedGetCardTargetKeys +
            listOfNotNull(failedStrandedTargetKey(action))
        val targets = session.context.legalAttacks
            .asSequence()
            .filter { attack -> attack.attackerCountry !in continentNetwork }
            .filter { attack -> attack.isStrandedCardAttack() }
            .filter { attack ->
                JeffreyStrandedGetCardTarget.key(
                    attackerCountry = attack.attackerCountry,
                    defenderCountry = attack.defenderCountry,
                ) !in failedTargetKeys
            }
            .map { attack ->
                JeffreyStrandedGetCardTarget(
                    attackerCountry = attack.attackerCountry,
                    defenderCountry = attack.defenderCountry,
                    attackerTroops = attack.attackerTroops,
                    defenderTroops = attack.defenderTroops,
                )
            }
            .sortedWith(
                compareBy<JeffreyStrandedGetCardTarget>(
                    JeffreyStrandedGetCardTarget::defenderTroops,
                    { target -> -target.attackerTroops },
                    JeffreyStrandedGetCardTarget::attackerCountry,
                    JeffreyStrandedGetCardTarget::defenderCountry,
                )
            )
            .toList()
        session.context.strandedGetCardTargets.addAll(targets)
    }

    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyStrandedGetCardObjective(
                noTargetReason = noTargetReason(session),
            )
        )

    private fun noTargetReason(session: JeffreyAiSession): String =
        when {
            session.context.playerConquered -> "card already captured this turn"
            session.context.pickedContinentCountryIds.isEmpty() -> "no picked continent"
            else -> "no stranded no-draft card target"
        }

    private fun failedStrandedTargetKey(action: GameAction?): String? =
        if (action is GameAction.AttackCountry && !action.conquered) {
            JeffreyStrandedGetCardTarget.key(
                attackerCountry = action.attackerCountry,
                defenderCountry = action.defenderCountry,
            )
        } else {
            null
        }

    private fun AiLegalAttack.isStrandedCardAttack(): Boolean =
        when (defenderTroops) {
            1 -> attackerTroops >= 3
            2 -> attackerTroops >= 4
            else -> false
        }
}
