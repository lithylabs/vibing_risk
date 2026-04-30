package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*

interface AiSession {
    val memory: AiMemory

    /**
     * Creates the action to use when no plan can act from the current session.
     */
    fun endPhaseAction(): GameAction
}

/**
 * Long-term storage for rule AI across turns and process runs.
 */
interface AiMemory {
    var lastKnownActionIndex: Int
}
