package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*

data object JeffreyEnemyGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        action: GameAction?,
        mapConfig: MapConfig,
    ) {
        session.context.pickedEnemy = null
        val activePlayerIds = gameState.map.values
            .mapTo(mutableSetOf(), CountryState::ownerId)
        if (session.memory.enemyPlayerId !in activePlayerIds) {
            session.memory.enemyPlayerId = null
        }
        if (!isMidGame(session, gameState, mapConfig, activePlayerIds)) {
            return
        }

        val rememberedEnemyId = session.memory.enemyPlayerId
        if (rememberedEnemyId != null) {
            session.context.pickedEnemy = JeffreyEnemyPick(
                playerId = rememberedEnemyId,
                reason = "remembered enemy",
            )
            return
        }

        val pickedEnemy = continentBreaker(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
            activePlayerIds = activePlayerIds,
        ) ?: breakableEnemyContinent(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
            activePlayerIds = activePlayerIds,
        )
        session.context.pickedEnemy = pickedEnemy
        session.memory.enemyPlayerId = pickedEnemy?.playerId
    }

    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyEnemyObjective(
                enemy = session.context.pickedEnemy,
                unavailableReason = enemyUnavailableReason(session),
            )
        )

    private fun isMidGame(
        session: JeffreyAiSession,
        gameState: GameState,
        mapConfig: MapConfig,
        activePlayerIds: Set<String>,
    ): Boolean {
        if (activePlayerIds.isEmpty()) {
            return false
        }
        val ownedContinents = mapConfig.continents.count { continent ->
            continent.countryIds.all { countryId ->
                gameState.map[countryId]?.ownerId == session.memory.playerId
            }
        }
        val requiredContinents = ceil(mapConfig.continents.size.toDouble() / activePlayerIds.size).toInt()
        return ownedContinents >= requiredContinents
    }

    private fun continentBreaker(
        session: JeffreyAiSession,
        gameState: GameState,
        mapConfig: MapConfig,
        activePlayerIds: Set<String>,
    ): JeffreyEnemyPick? {
        val aiPlayerId = session.memory.playerId
        return session.context.recentActions
            .asReversed()
            .filterIsInstance<GameAction.AttackCountry>()
            .firstNotNullOfOrNull { action ->
                val enemyPlayerId = action.playerId
                if (
                    !action.conquered ||
                    action.defenderOwnerId != aiPlayerId ||
                    enemyPlayerId == aiPlayerId ||
                    enemyPlayerId !in activePlayerIds
                ) {
                    return@firstNotNullOfOrNull null
                }
                val brokenContinent = mapConfig.continents.firstOrNull { continent ->
                    action.defenderCountry in continent.countryIds &&
                        continent.countryIds
                            .filter { countryId -> countryId != action.defenderCountry }
                            .all { countryId -> gameState.map[countryId]?.ownerId == aiPlayerId }
                } ?: return@firstNotNullOfOrNull null
                JeffreyEnemyPick(
                    playerId = enemyPlayerId,
                    reason = "broke complete continent",
                    targetContinentId = brokenContinent.id,
                    targetCountryId = action.defenderCountry,
                )
            }
    }

    private fun breakableEnemyContinent(
        session: JeffreyAiSession,
        gameState: GameState,
        mapConfig: MapConfig,
        activePlayerIds: Set<String>,
    ): JeffreyEnemyPick? {
        val aiPlayerId = session.memory.playerId
        val mapHelper = MapHelper(gameState, mapConfig)
        val aiCountries = session.context.ownedCountriesByPlayer[aiPlayerId].orEmpty()
        return mapConfig.continents
            .flatMap { continent ->
                activePlayerIds
                    .filter { playerId -> playerId != aiPlayerId }
                    .mapNotNull { enemyPlayerId ->
                        if (!continent.countryIds.all { countryId -> gameState.map[countryId]?.ownerId == enemyPlayerId }) {
                            return@mapNotNull null
                        }
                        val breakTarget = continent.countryIds
                            .mapNotNull { countryId ->
                                val target = gameState.map[countryId] ?: return@mapNotNull null
                                val source = aiCountries.firstOrNull { sourceCountryId ->
                                    val source = gameState.map[sourceCountryId] ?: return@firstOrNull false
                                    source.troopCount >= target.troopCount * BREAK_ATTACK_TROOP_MULTIPLIER &&
                                        countryId in mapHelper.countryIdsWithinDistance(setOf(sourceCountryId), BREAK_DISTANCE)
                                } ?: return@mapNotNull null
                                EnemyBreakTarget(
                                    enemyPlayerId = enemyPlayerId,
                                    continentId = continent.id,
                                    sourceCountryId = source,
                                    targetCountryId = countryId,
                                    targetTroops = target.troopCount,
                                )
                            }
                            .minWithOrNull(
                                compareBy<EnemyBreakTarget>(
                                    EnemyBreakTarget::targetTroops,
                                    EnemyBreakTarget::targetCountryId,
                                    EnemyBreakTarget::sourceCountryId,
                                )
                            )
                            ?: return@mapNotNull null
                        breakTarget
                    }
            }
            .filterNot { target ->
                canCounterBreakAiContinent(
                    session = session,
                    gameState = gameState,
                    mapConfig = mapConfig,
                    enemyPlayerId = target.enemyPlayerId,
                )
            }
            .minWithOrNull(
                compareBy<EnemyBreakTarget>(
                    EnemyBreakTarget::targetTroops,
                    EnemyBreakTarget::targetCountryId,
                    EnemyBreakTarget::enemyPlayerId,
                )
            )
            ?.let { target ->
                JeffreyEnemyPick(
                    playerId = target.enemyPlayerId,
                    reason = "breakable continent without counterattack",
                    targetContinentId = target.continentId,
                    sourceCountryId = target.sourceCountryId,
                    targetCountryId = target.targetCountryId,
                )
            }
    }

    private fun canCounterBreakAiContinent(
        session: JeffreyAiSession,
        gameState: GameState,
        mapConfig: MapConfig,
        enemyPlayerId: String,
    ): Boolean {
        val aiPlayerId = session.memory.playerId
        val mapHelper = MapHelper(gameState, mapConfig)
        val aiContinents = mapConfig.continents.filter { continent ->
            continent.countryIds.all { countryId -> gameState.map[countryId]?.ownerId == aiPlayerId }
        }
        if (aiContinents.isEmpty()) {
            return false
        }
        val enemyCountries = session.context.ownedCountriesByPlayer[enemyPlayerId].orEmpty()
        return aiContinents.any { continent ->
            continent.countryIds.any { aiCountryId ->
                val aiCountry = gameState.map[aiCountryId] ?: return@any false
                enemyCountries.any { enemyCountryId ->
                    val enemyCountry = gameState.map[enemyCountryId] ?: return@any false
                    enemyCountry.troopCount >= aiCountry.troopCount * BREAK_ATTACK_TROOP_MULTIPLIER &&
                        aiCountryId in mapHelper.countryIdsWithinDistance(setOf(enemyCountryId), COUNTER_ATTACK_DISTANCE)
                }
            }
        }
    }

    private fun enemyUnavailableReason(session: JeffreyAiSession): String =
        session.context.pickedEnemy?.reason ?: "no enemy selected"

    private data class EnemyBreakTarget(
        val enemyPlayerId: String,
        val continentId: String,
        val sourceCountryId: String,
        val targetCountryId: String,
        val targetTroops: Int,
    )

    private const val BREAK_DISTANCE = 2
    private const val COUNTER_ATTACK_DISTANCE = 2
    private const val BREAK_ATTACK_TROOP_MULTIPLIER = 3
}
