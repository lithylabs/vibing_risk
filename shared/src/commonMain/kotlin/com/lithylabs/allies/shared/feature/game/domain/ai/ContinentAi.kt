package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

object ContinentAi : Ai {
    override fun nextStep(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
        actionHistory: List<GameAction>,
    ): RandomAiStep =
        RandomAi.nextStep(
            gameState = gameState,
            mapConfig = mapConfig,
            random = random,
            actionHistory = actionHistory,
        )
}
