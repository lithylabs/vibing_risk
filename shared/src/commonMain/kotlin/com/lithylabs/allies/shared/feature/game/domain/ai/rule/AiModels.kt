package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*

interface AiSession {
    val memory: AiMemory
    val phase: TurnPhase

    fun restoreMemory(inputMemory: AiMemory) {
        memory.lastKnownActionIndex = inputMemory.lastKnownActionIndex
    }

    /**
     * Updates cheap turn facts that objectives need between strategic analysis windows.
     */
    fun syncTurnState(
        gameState: GameState,
        action: GameAction?,
    ) {
        action?.let { appliedAction -> memory.lastKnownActionIndex = appliedAction.actionIndex }
    }

    fun seedActionHistory(actionHistory: List<GameAction>) = Unit

    /**
     * Creates the action to use when no objective can act from the current session.
     */
    fun endPhaseAction(): GameAction
}

/**
 * Long-term storage for rule AI across turns and process runs.
 */
interface AiMemory {
    var lastKnownActionIndex: Int
}
