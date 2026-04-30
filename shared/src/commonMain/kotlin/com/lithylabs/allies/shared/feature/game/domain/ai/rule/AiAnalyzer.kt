package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Skill that extracts facts from game state into the rule-AI session.
 */
interface AiAnalyzer<Session : AiSession> : AiSkill<Session> {
    /**
     * Updates session memory or context from [step].
     */
    fun analyze(
        session: Session,
        step: GameStep,
        mapConfig: MapConfig,
    )
}
