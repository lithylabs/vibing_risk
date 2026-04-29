package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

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
class JeffreyStyleAi(
    private val mapConfig: MapConfig,
    newGameSteps: List<GameStep>,
    memory: JeffreyAiMemory,
    private val situationAnalyzer: JeffreySituationAnalyzer = JeffreySituationAnalyzer(),
    private val goalCreator: JeffreyGoalCreator = JeffreyGoalCreator(),
    private val planCreator: JeffreyPlanCreator = JeffreyPlanCreator(),
    private val actionCreator: JeffreyActionCreator = JeffreyActionCreator(),
) {
    private val session: JeffreyAiSession = JeffreyAiSession(memory)

    val currentMemory: JeffreyAiMemory
        get() = session.memory

    init {
        require(newGameSteps.isNotEmpty()) {
            "JeffreyStyleAi requires at least one GameStep to initialize a turn."
        }
        situationAnalyzer.analyzeHistory(
            session = session,
            steps = newGameSteps,
            mapConfig = mapConfig,
        )
    }

    /**
     * Creates the initial turn plan and returns its first action.
     *
     * Call this once after construction. The constructor has already analyzed the
     * initial situation; this method creates goals, creates a plan, and emits the
     * first action.
     *
     * A returned [GameAction.EndTurn] means this AI has completed its turn; callers
     * should not call [nextStep] on this instance.
     */
    fun firstStep(): GameAction =
        planAndCreateAction()

    /**
     * Returns the next action this AI wants to take after [lastStep].
     *
     * The caller should pass the most recent game step produced by the game engine,
     * including the result of this AI's previous action. This method updates the
     * current situation, keeps using the existing plan while it remains feasible,
     * and rebuilds the goals and plan only when the current game state makes that
     * necessary.
     *
     * A returned [GameAction.EndTurn] means this AI has completed its turn; callers
     * should stop calling [nextStep] on this instance.
     */
    fun nextStep(lastStep: GameStep): GameAction {
        situationAnalyzer.analyze(
            session = session,
            step = lastStep,
            mapConfig = mapConfig,
        )
        if (!actionCreator.isPlanFeasible(session)) {
            return planAndCreateAction()
        }
        return actionCreator.createAction(session)
    }

    /**
     * Builds a new plan from the session's already-analyzed situation and returns
     * the first action from that plan.
     *
     * The session is expected to contain a current situation before this method is
     * called.
     */
    private fun planAndCreateAction(): GameAction {
        goalCreator.createGoals(session)
        planCreator.createPlan(session)
        return actionCreator.createAction(session)
    }
}
