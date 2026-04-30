package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Analyzes currently legal attacks for future attack-oriented goals.
 */
object JeffreyLegalAttackGoalAnalyzer : AiAnalyzer<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        step: GameStep,
        mapConfig: MapConfig,
    ) {
        val gameState = step.gameState
        val existingContext = session.context
        session.context = JeffreyAiContext(
            phase = gameState.phase,
            nextActionIndex = gameState.nextActionIndex,
            draftTroopsRemaining = existingContext.draftTroopsRemaining,
            ownedCountries = existingContext.ownedCountries,
            legalAttacks = legalAttacks(
                gameState = gameState,
                mapConfig = mapConfig,
                playerId = session.memory.playerId,
            ),
        )
    }

    /**
     * Identifies attack options available to [playerId] in the supplied board state.
     */
    private fun legalAttacks(
        gameState: GameState,
        mapConfig: MapConfig,
        playerId: Int,
    ): List<AiLegalAttack> =
        gameState.map
            .filterValues { country -> country.ownerId == playerId && country.troopCount > 1 }
            .flatMap { (attackerCountryId, attackerCountry) ->
                MapLogic.adjacentCountryIds(mapConfig, attackerCountryId)
                    .mapNotNull { defenderCountryId ->
                        val defenderCountry = gameState.map[defenderCountryId] ?: return@mapNotNull null
                        if (defenderCountry.ownerId == playerId) {
                            return@mapNotNull null
                        }

                        AiLegalAttack(
                            attackerCountry = attackerCountryId,
                            defenderCountry = defenderCountryId,
                            attackerTroops = attackerCountry.troopCount,
                            defenderTroops = defenderCountry.troopCount,
                            defenderPlayerId = defenderCountry.ownerId,
                        )
                    }
            }
}
