package com.lithylabs.allies.shared.feature.game.domain.ai.rule

/**
 * Marker interface for a capability used by AiRule.
 *
 * A skill may analyze game state, create goals, or do both by implementing the
 * more specific AiAnalyzer and AiGoal interfaces.
 */
interface AiSkill<Session : AiSession>
