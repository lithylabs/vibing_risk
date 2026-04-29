package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Updates the AI's available facts from game history and the latest board state.
 *
 * Memory and context are both facts from the AI's point of view. Memory persists
 * across turns; context is rebuilt for the current board state. This analyzer owns
 * both updates so later stages can read a coherent situation from the session.
 */
class JeffreySituationAnalyzer {
    /**
     * Updates long-lived memory facts from newly observed game steps.
     *
     * Each step is analyzed in order so history processing follows the same path
     * as live turn updates.
     */
    fun analyzeHistory(
        session: JeffreyAiSession,
        steps: List<GameStep>,
        mapConfig: MapConfig,
    ) {
        steps.forEach { step ->
            analyze(
                session = session,
                step = step,
                mapConfig = mapConfig,
            )
        }
    }

    /**
     * Updates memory and rebuilds context from [step].
     *
     * This prepares the session for goal creation, planning, and action creation.
     */
    fun analyze(
        session: JeffreyAiSession,
        step: GameStep,
        mapConfig: MapConfig,
    ) {
        updateMemory(session, step)

        val gameState = step.gameState
        session.context = JeffreyContext(
            phase = gameState.phase,
            nextActionIndex = gameState.nextActionIndex,
            draftTroopsRemaining = gameState.playerResources,
            ownedCountries = ownedCountries(
                gameState = gameState,
                playerId = session.memory.playerId,
            ),
            legalAttacks = legalAttacks(
                gameState = gameState,
                mapConfig = mapConfig,
                playerId = session.memory.playerId,
            ),
        )
    }

    /**
     * Carries forward any facts from [step] that must survive beyond the current
     * turn.
     */
    private fun updateMemory(
        session: JeffreyAiSession,
        step: GameStep,
    ) {
        session.memory = session.memory.copy(
            lastKnownActionIndex = step.action.actionIndex,
        )
    }

    /**
     * Identifies countries currently owned by [playerId].
     */
    private fun ownedCountries(
        gameState: GameState,
        playerId: Int,
    ): List<String> =
        gameState.map
            .filterValues { country -> country.ownerId == playerId }
            .keys
            .toList()

    /**
     * Identifies attack options available to [playerId] in the supplied board state.
     */
    private fun legalAttacks(
        gameState: GameState,
        mapConfig: MapConfig,
        playerId: Int,
    ): List<JeffreyLegalAttack> =
        gameState.map
            .filterValues { country -> country.ownerId == playerId && country.troopCount > 1 }
            .flatMap { (attackerCountryId, attackerCountry) ->
                MapLogic.adjacentCountryIds(mapConfig, attackerCountryId)
                    .mapNotNull { defenderCountryId ->
                        val defenderCountry = gameState.map[defenderCountryId] ?: return@mapNotNull null
                        if (defenderCountry.ownerId == playerId) {
                            return@mapNotNull null
                        }

                        JeffreyLegalAttack(
                            attackerCountry = attackerCountryId,
                            defenderCountry = defenderCountryId,
                            attackerTroops = attackerCountry.troopCount,
                            defenderTroops = defenderCountry.troopCount,
                            defenderPlayerId = defenderCountry.ownerId,
                        )
                    }
            }
}
