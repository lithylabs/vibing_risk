package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

/**
 * Turn-scoped AI instance created from a [PlayerController].
 *
 * Implementations may opt into durable memory and persisted action history. GamePlayService
 * owns loading those optional inputs, then seeds the AI before asking for actions.
 */
interface Ai {
    fun getMemoryId(): String? = null

    fun getActionHistoryIndex(): Int? = null

    fun seed(input: AiSeed)

    fun firstAction(): GameAction

    fun nextAction(
        gameState: GameState,
        lastAction: GameAction,
    ): GameAction

    fun exportMemory(): AiMemory? = null
}

data class AiConfig(
    val gameId: String,
    val playerId: String,
    val mapConfig: MapConfig,
    val random: Random,
)

data class AiSeed(
    val gameState: GameState,
    val lastAction: GameAction?,
    val memory: AiMemory?,
    val actionHistory: List<GameAction>,
)
