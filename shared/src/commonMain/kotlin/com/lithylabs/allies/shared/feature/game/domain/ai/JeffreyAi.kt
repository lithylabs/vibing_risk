package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

object JeffreyAi : Ai {
    override fun nextAction(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
        aiActionsThisTurn: List<GameAction>,
    ): GameAction {
        val currentPlayerId = gameState.currentPlayerId
        val latestAction = aiActionsThisTurn.lastOrNull()
            ?: GameAction.StartGame(
                actionIndex = (gameState.nextActionIndex - 1).coerceAtLeast(0),
                playerId = currentPlayerId,
            )
        val session = JeffreyAiSession(
            memory = JeffreyMemory(
                lastKnownActionIndex = latestAction.actionIndex,
                playerId = currentPlayerId,
            ),
            context = JeffreyAiContext(
                phase = gameState.phase,
                nextActionIndex = gameState.nextActionIndex,
                attackActionsThisTurn = aiActionsThisTurn.count { action -> action is GameAction.AttackCountry },
            ),
        )
        return JeffreyRuleAi(
            mapConfig = mapConfig,
            newGameSteps = listOf(
                GameStep(
                    action = latestAction,
                    gameState = gameState,
                )
            ),
            session = session,
            random = random,
        ).firstStep()
    }
}
