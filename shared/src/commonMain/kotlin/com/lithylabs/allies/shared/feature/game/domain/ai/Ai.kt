package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

interface Ai {
    fun nextStep(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random = Random.Default,
        actionHistory: List<GameAction> = emptyList(),
    ): RandomAiStep
}
