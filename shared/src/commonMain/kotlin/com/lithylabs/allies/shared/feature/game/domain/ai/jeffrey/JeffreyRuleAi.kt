package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

/**
 * Turn-scoped rules AI modeled after Jeffrey's play style.
 *
 * Construct a new instance for each AI turn. Construction analyzes [newGameSteps]
 * into the session so persisted memory and current context are ready before any
 * action is requested. It does not create goals, create a plan, or emit an action.
 *
 * Call [firstStep] to create goals, create a plan, and emit the first action from
 * the already-analyzed initial situation. After the game engine applies that action,
 * call [nextStep] with the resulting latest [GameStep] until an action of
 * [GameAction.EndTurn] is returned. The game engine should keep [currentMemory] after
 * the turn so it can be supplied to the next JeffreyStyleAi instance.
 */
class JeffreyRuleAi(
    mapConfig: MapConfig,
    newGameSteps: List<GameStep>,
    session: JeffreyAiSession,
    skills: List<AiSkill<JeffreyAiSession>> = listOf(
        JeffreyBasicAnalyzer,
        JeffreyLegalAttackGoalAnalyzer,
        JeffreyContinentGoal,
        JeffreyTradeCardsGoal,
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
    random = random,
    logAnalyzerTiming = true,
)
