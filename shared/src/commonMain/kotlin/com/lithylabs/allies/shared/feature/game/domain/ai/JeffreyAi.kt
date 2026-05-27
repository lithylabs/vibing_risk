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
    combatSkills: List<AiSkill<JeffreyAiSession>> = defaultCombatSkills,
    fortifySkills: List<AiSkill<JeffreyAiSession>> = defaultFortifySkills,
) : RuleAi<JeffreyAiSession>(
    mapConfig = config.mapConfig,
    session = JeffreyAiSession(
        memory = memory,
        context = context,
    ),
    combatSkills = combatSkills,
    fortifySkills = fortifySkills,
    objectiveRanking = JeffreyObjectiveRanking,
    random = config.random,
    logAnalyzerTiming = false,
) {
    override fun getMemoryId(): String = "jeffrey:${config.playerId}"

    companion object {
        private val defaultCombatSkills: List<AiSkill<JeffreyAiSession>> = listOf(
            JeffreyBasicAnalyzer,
            JeffreyLegalAttackGoalAnalyzer,
            JeffreyContinentGoal,
            JeffreyStrandedGetCardGoal,
            JeffreyTradeCardsGoal,
            JeffreyGetCardGoal,
            JeffreyDraftRandomlyGoal,
            JeffreyKillGoal,
            JeffreyEnemyGoal,
            // JeffreyAttackRandomlyGoal,
        )
        private val defaultFortifySkills: List<AiSkill<JeffreyAiSession>> = listOf(
            JeffreyBasicAnalyzer,
            JeffreyFortifyGoal,
        )

        fun create(config: AiConfig): Ai = JeffreyAi(config)
    }
}
