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
    newGameSteps: List<GameStep>? = null,
    session: JeffreyAiSession,
    skills: List<AiSkill<JeffreyAiSession>> = listOf(
        JeffreyBasicAnalyzer,
        JeffreyLegalAttackGoalAnalyzer,
        JeffreyContinentGoal,
        JeffreyTradeCardsGoal,
        JeffreyGetCardGoal,
        JeffreyDraftRandomlyGoal,
        JeffreyKillGoal,
        JeffreyAttackRandomlyGoal,
    ),
    random: Random = Random.Default,
) : RuleAi<JeffreyAiSession>(
    mapConfig = mapConfig,
    newGameSteps = newGameSteps,
    session = session,
    skills = skills,
    objectiveRanking = JeffreyObjectiveRanking,
    random = random,
    logAnalyzerTiming = true,
)
