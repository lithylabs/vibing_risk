package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

class JeffreyAi(
    private val config: AiConfig,
    memory: JeffreyMemory = JeffreyMemory(playerId = config.playerId),
    context: JeffreyAiContext = JeffreyAiContext(
        phase = TurnPhase.Draft,
        nextActionIndex = 0,
    ),
    skills: List<AiSkill<JeffreyAiSession>> = defaultSkills,
) : RuleAi<JeffreyAiSession>(
    mapConfig = config.mapConfig,
    session = JeffreyAiSession(
        memory = memory,
        context = context,
    ),
    skills = skills,
    objectiveRanking = JeffreyObjectiveRanking,
    random = config.random,
    logAnalyzerTiming = true,
) {
    override fun getMemoryId(): String = "jeffrey:${config.playerId}"

    companion object {
        private val defaultSkills: List<AiSkill<JeffreyAiSession>> = listOf(
            JeffreyBasicAnalyzer,
            JeffreyLegalAttackGoalAnalyzer,
            JeffreyContinentGoal,
            JeffreyTradeCardsGoal,
            JeffreyGetCardGoal,
            JeffreyDraftRandomlyGoal,
            JeffreyKillGoal,
            JeffreyAttackRandomlyGoal,
        )

        fun create(config: AiConfig): Ai = JeffreyAi(config)
    }
}
