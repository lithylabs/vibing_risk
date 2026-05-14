package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*
import kotlin.time.*

/**
 * Base class for rule-based AI implementations.
 *
 * RuleAi owns the lifecycle: analyzing game history, asking skills for plans,
 * and returning one game action at a time.
 */
open class RuleAi<Session: AiSession>(
    private val mapConfig: MapConfig,
    newGameSteps: List<GameStep>,
    private val session: Session,
    private val skills: List<AiSkill<Session>>,
    private val random: Random = Random.Default,
    private val logAnalyzerTiming: Boolean = false,
) {
    private var plans: List<AiPlan<Session>> = emptyList()

    /**
     * Memory that should be retained and supplied to the next AI turn.
     */
    val currentMemory: AiMemory
        get() = session.memory

    init {
        require(newGameSteps.isNotEmpty()) {
            "AiRule requires at least one GameStep to initialize a turn."
        }
        historyAnalyze(newGameSteps)
    }

    /**
     * Creates plans from the analyzed opening state and returns the first action.
     */
    fun firstStep(): GameAction {
        createPlans()
        return createAction()
    }

    /**
     * Analyzes the latest game step and returns the next action.
     */
    fun nextStep(lastStep: GameStep): GameAction {
        analyze(lastStep)
        return createAction()
    }

    /**
     * Runs analyzers over each new history step in order.
     */
    private fun historyAnalyze(steps: List<GameStep>) {
        steps.forEach { step -> analyze(step) }
    }

    /**
     * Updates memory and asks analyzer skills to update context facts.
     */
    fun analyze(step: GameStep) {
        session.memory.lastKnownActionIndex = step.action.actionIndex
        skills.filterIsInstance<AiAnalyzer<Session>>()
            .forEach { analyzer ->
                val startedAt = TimeSource.Monotonic.markNow()
                analyzer.analyze(
                    session = session,
                    step = step,
                    mapConfig = mapConfig,
                )
                if (logAnalyzerTiming) {
                    println(
                        "JeffreyAi analyzer ${analyzer.analyzerName()} took ${startedAt.elapsedNow()} " +
                            "for action ${step.action.actionIndex}"
                    )
                }
            }
    }

    private fun AiAnalyzer<Session>.analyzerName(): String =
        this::class.simpleName ?: toString()

    /**
     * Creates and orders plans from goal skills.
     */
    private fun createPlans() {
        plans = skills.filterIsInstance<AiGoal<Session>>()
            .mapNotNull { goal -> goal.createPlan(session) }
            .sortedByDescending(AiPlan<Session>::strength)
    }

    /**
     * Creates an action from the first feasible plan, replanning when needed.
     */
    private fun createAction(): GameAction {
        val feasiblePlan = plans.firstOrNull { plan -> plan.isFeasible(session) }
            ?: run {
                createPlans()
                plans.firstOrNull { plan -> plan.isFeasible(session) }
            }

        return feasiblePlan?.createAction(session, random) ?: endPhase()
    }

    /**
     * Creates the phase-ending action used when no current plan can act.
     */
    private fun endPhase(): GameAction {
        return session.endPhaseAction()
    }
}
