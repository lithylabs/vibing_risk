package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Skill that extracts facts from game state into the rule-AI session.
 */
interface AiAnalyzer<Session : AiSession> : AiSkill<Session> {
    /**
     * Updates session memory or context from the latest applied action and resulting state.
     */
    fun analyze(
        session: Session,
        gameState: GameState,
        action: GameAction?,
        mapConfig: MapConfig,
    )

    fun analyze(
        session: Session,
        step: GameStep,
        mapConfig: MapConfig,
    ) {
        analyze(
            session = session,
            gameState = step.gameState,
            action = step.action,
            mapConfig = mapConfig,
        )
    }
}
