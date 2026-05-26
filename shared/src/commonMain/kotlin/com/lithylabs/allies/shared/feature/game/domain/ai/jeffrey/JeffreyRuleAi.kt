package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

/**
 * Turn-scoped rules AI modeled after Jeffrey's play style.
 *
 * Construct a new instance for each AI turn, seed it with the latest state/action,
 * then ask for actions until [GameAction.EndTurn] is returned.
 */
class JeffreyRuleAi(
    mapConfig: MapConfig,
    session: JeffreyAiSession,
    combatSkills: List<AiSkill<JeffreyAiSession>> = listOf(
        JeffreyBasicAnalyzer,
        JeffreyLegalAttackGoalAnalyzer,
        JeffreyContinentGoal,
        JeffreyStrandedGetCardGoal,
        JeffreyTradeCardsGoal,
        JeffreyContinentCardGoal,
        JeffreyGetCardGoal,
        JeffreyDraftRandomlyGoal,
        JeffreyKillGoal,
        JeffreyEnemyGoal,
        JeffreyAttackRandomlyGoal,
    ),
    fortifySkills: List<AiSkill<JeffreyAiSession>> = listOf(
        JeffreyBasicAnalyzer,
        JeffreyContinentGoal,
    ),
    random: Random = Random.Default,
) : RuleAi<JeffreyAiSession>(
    mapConfig = mapConfig,
    session = session,
    combatSkills = combatSkills,
    fortifySkills = fortifySkills,
    objectiveRanking = JeffreyObjectiveRanking,
    random = random,
    logAnalyzerTiming = false,
)
