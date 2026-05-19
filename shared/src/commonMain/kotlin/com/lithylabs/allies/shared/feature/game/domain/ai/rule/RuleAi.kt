package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.ai.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*
import kotlin.time.*

/**
 * Base class for rule-based AI implementations.
 *
 * RuleAi owns the lifecycle: analyzing game history, asking skills for objectives,
 * evaluating the objective ledger, and returning one game action at a time.
 */
open class RuleAi<Session: AiSession>(
    private val mapConfig: MapConfig,
    newGameSteps: List<GameStep>? = null,
    private val session: Session,
    private val skills: List<AiSkill<Session>>,
    private val random: Random = Random.Default,
    private val logAnalyzerTiming: Boolean = false,
) : Ai {
    private val objectives: MutableList<AiObjective<Session>> = mutableListOf()

    /**
     * Memory that should be retained and supplied to the next AI turn.
     */
    val currentMemory: AiMemory
        get() = session.memory

    init {
        newGameSteps?.let { steps ->
            require(steps.isNotEmpty()) {
                "AiRule requires at least one GameStep to initialize a turn."
            }
            steps.forEach { step ->
                analyze(
                    gameState = step.gameState,
                    action = step.action,
                )
            }
        }
    }

    override fun getActionHistoryIndex(): Int = session.memory.lastKnownActionIndex

    override fun seed(input: AiSeed) {
        input.memory?.let { memory ->
            session.memory.lastKnownActionIndex = memory.lastKnownActionIndex
        }
        input.actionHistory.maxOfOrNull(GameAction::actionIndex)
            ?.let { actionIndex -> session.memory.lastKnownActionIndex = actionIndex }
        analyze(
            gameState = input.gameState,
            action = input.lastAction ?: GameAction.StartGame(
                actionIndex = (input.gameState.nextActionIndex - 1).coerceAtLeast(0),
                playerId = input.gameState.currentPlayerId,
            ),
        )
    }

    override fun exportMemory(): AiMemory = session.memory

    /**
     * Creates objectives from the analyzed opening state and returns the first action.
     */
    override fun firstAction(): GameAction {
        createObjectives()
        return createObjectiveAction()
    }

    /**
     * Analyzes the latest game step and returns the next action.
     */
    override fun nextAction(
        gameState: GameState,
        lastAction: GameAction,
    ): GameAction {
        analyze(
            gameState = gameState,
            action = lastAction,
        )
        evaluateObjectives(lastAction)
        if (
            session.phase == TurnPhase.Fortify &&
            lastAction is GameAction.FortifyCountry &&
            lastAction.playerId == gameState.currentPlayerId
        ) {
            return endPhase()
        }
        return createObjectiveAction()
    }

    fun firstStep(): GameAction =
        firstAction()

    fun nextStep(lastStep: GameStep): GameAction =
        nextAction(
            gameState = lastStep.gameState,
            lastAction = lastStep.action,
        )

    /**
     * Updates memory and asks analyzer skills to update context facts.
     */
    fun analyze(
        gameState: GameState,
        action: GameAction?,
    ) {
        action?.let { appliedAction -> session.memory.lastKnownActionIndex = appliedAction.actionIndex }
        skills.filterIsInstance<AiAnalyzer<Session>>()
            .forEach { analyzer ->
                val startedAt = TimeSource.Monotonic.markNow()
                analyzer.analyze(
                    session = session,
                    gameState = gameState,
                    action = action,
                    mapConfig = mapConfig,
                )
                if (logAnalyzerTiming) {
                    println(
                        "JeffreyAi analyzer ${analyzer.analyzerName()} took ${startedAt.elapsedNow()} " +
                            "for action ${action?.actionIndex}"
                    )
                }
            }
    }

    private fun AiAnalyzer<Session>.analyzerName(): String =
        this::class.simpleName ?: toString()

    /**
     * Creates initial objectives from goal skills.
     */
    private fun createObjectives() {
        objectives.clear()
        objectives += skills.filterIsInstance<AiGoal<Session>>()
            .map { goal -> goal.createObjective(session) }
    }

    /**
     * Evaluates all active objectives and appends replacements requested by their goals.
     */
    private fun evaluateObjectives(lastAction: GameAction) {
        val replacements = mutableListOf<AiObjective<Session>>()
        objectives
            .filter { objective -> objective.status == AiObjectiveStatus.Active }
            .forEach { objective ->
                val evaluation = objective.evaluate(session, lastAction)
                objective.status = evaluation.status
                objective.statusReason = evaluation.reason
                if (evaluation.status == AiObjectiveStatus.Replace) {
                    objective.goal.createReplacementObjective(session, objective)
                        .let(replacements::add)
                }
            }

        objectives += replacements
    }

    /**
     * Creates an action from the strongest objective for the current phase.
     */
    private fun createObjectiveAction(): GameAction {
        val rankedObjectives = objectives
            .map { objective -> objective to objective.getPhaseStrength(session) }
            .sortedByDescending { (_, strength) -> strength }
        val selectedObjective = rankedObjectives.firstOrNull()?.first
            ?: return endPhase()
        if (rankedObjectives.first().second < 0) {
            return endPhase()
        }

        val action = selectedObjective.createPhaseAction()
        return action.withComment(
            buildActionComment(
                action = action,
                selectedObjective = selectedObjective,
                rankedObjectives = rankedObjectives,
            )
        )
    }

    private fun buildActionComment(
        action: GameAction,
        selectedObjective: AiObjective<Session>,
        rankedObjectives: List<Pair<AiObjective<Session>, Int>>,
    ): String =
        buildString {
            appendLine("Phase: ${session.phase}")
            appendLine("Selected: ${selectedObjective.commentName}")
            selectedObjective.commentReason(session)
                ?.takeIf(String::isNotBlank)
                ?.let { reason -> appendLine("Reason: $reason") }
            appendLine("Action: ${action.actionTypeName()}")
            appendLine()
            appendLine("Objectives:")
            rankedObjectives.forEachIndexed { index, (objective, strength) ->
                append("${index + 1}. ${objective.commentName} | ${objective.status} | $strength")
                objective.statusReason
                    ?.takeIf(String::isNotBlank)
                    ?.let { reason -> append(" | $reason") }
                appendLine()
            }
        }.trimEnd()

    private fun AiObjective<Session>.createPhaseAction(): GameAction =
        when (session.phase) {
            TurnPhase.Draft -> createDraftAction(session, random)
            TurnPhase.Attack -> createAttackAction(session, random)
            TurnPhase.Fortify -> createFortifyAction(session, random)
        }

    /**
     * Creates the phase-ending action used when no current objective can act.
     */
    private fun endPhase(): GameAction {
        return session.endPhaseAction()
    }
}
