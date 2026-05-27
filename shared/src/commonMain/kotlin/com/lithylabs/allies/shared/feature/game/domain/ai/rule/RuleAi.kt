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
    private val session: Session,
    private val combatSkills: List<AiSkill<Session>>,
    private val fortifySkills: List<AiSkill<Session>> = combatSkills,
    private val objectiveRanking: ObjectiveRanking,
    private val random: Random = Random.Default,
    private val logAnalyzerTiming: Boolean = false,
) : Ai {
    private val objectives: MutableList<AiObjective<Session>> = mutableListOf()

    /**
     * Memory that should be retained and supplied to the next AI turn.
     */
    val currentMemory: AiMemory
        get() = session.memory

    override fun getActionHistoryIndex(): Int = session.memory.lastKnownActionIndex

    override fun seed(input: AiSeed) {
        input.memory?.let { memory ->
            session.restoreMemory(memory)
        }
        input.actionHistory.maxOfOrNull(GameAction::actionIndex)
            ?.let { actionIndex -> session.memory.lastKnownActionIndex = actionIndex }
        session.seedActionHistory(input.actionHistory)
        val seedActionIndex = (input.gameState.nextActionIndex - 1).coerceAtLeast(0)
        val seedAction = input.lastAction ?: GameAction.StartGame(
            actionIndex = seedActionIndex,
            playerId = input.gameState.currentPlayerId,
        )
        session.syncTurnState(
            gameState = input.gameState,
            action = seedAction,
        )
        analyze(
            gameState = input.gameState,
            action = seedAction,
            skills = combatSkills,
        )
    }

    override fun exportMemory(): AiMemory = session.memory

    /**
     * Creates objectives from the analyzed opening state and returns the first action.
     */
    override fun firstAction(): GameAction {
        createObjectives()
        processLastMove(lastAction = null)
        return createObjectiveAction()
    }

    /**
     * Updates objectives from the latest game step and returns the next action.
     */
    override fun nextAction(
        gameState: GameState,
        lastAction: GameAction,
    ): GameAction {
        session.syncTurnState(
            gameState = gameState,
            action = lastAction,
        )
        if (
            session.phase == TurnPhase.Fortify &&
            lastAction is GameAction.FortifyCountry &&
            lastAction.playerId == gameState.currentPlayerId
        ) {
            return endPhase()
        }
        if (lastAction is GameAction.EndAttack) {
            enterFortifyWindow(
                gameState = gameState,
                action = lastAction,
            )
        }
        processLastMove(lastAction)
        return createObjectiveAction()
    }

    fun firstStep(): GameAction =
        firstAction()

    /**
     * Updates memory and asks analyzer skills to update context facts.
     */
    fun analyze(
        gameState: GameState,
        action: GameAction?,
        skills: List<AiSkill<Session>> = combatSkills,
    ) {
        session.syncTurnState(gameState, action)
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
                    val elapsed = startedAt.elapsedNow()
                    println(
                        "JeffreyAi analyzer ${analyzer.analyzerName()} took $elapsed " +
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
        objectives += createRankedObjectives(combatSkills)
    }

    private fun enterFortifyWindow(
        gameState: GameState,
        action: GameAction,
    ) {
        analyze(
            gameState = gameState,
            action = action,
            skills = fortifySkills,
        )
        objectives.clear()
        objectives += createRankedObjectives(fortifySkills)
    }

    private fun createRankedObjectives(skills: List<AiSkill<Session>>): List<AiObjective<Session>> =
        skills.filterIsInstance<AiGoal<Session>>()
            .flatMap { goal -> goal.createObjectives(session) }
            .sortedByDescending { objective -> objectiveRanking.priority(objective::class) }

    private fun processLastMove(lastAction: GameAction?) {
        objectives.forEach { objective ->
            val status = objective.processLastMove(
                session = session,
                lastAction = lastAction,
                objectives = objectives,
            )
            objective.status = status
        }
    }

    /**
     * Creates an action from the highest-ranked objective that can act in the current phase.
     */
    private fun createObjectiveAction(): GameAction {
        val selectedObjective = objectives
            .firstOrNull { objective -> objective.status == AiObjectiveStatus.Active }
            ?: return endPhase()
        val action = selectedObjective.createPhaseAction()
        val comment = buildActionComment(
            action = action,
            selectedObjective = selectedObjective,
            objectives = objectives,
        )
        return action.withComment(
            comment
        )
    }

    private fun buildActionComment(
        action: GameAction,
        selectedObjective: AiObjective<Session>,
        objectives: List<AiObjective<Session>>,
    ): String =
        buildString {
            appendLine("Phase: ${session.phase}")
            appendLine("Selected: ${selectedObjective.commentName}")
            val selectedReason = selectedObjective.commentReason(session)
            selectedReason
                ?.takeIf(String::isNotBlank)
                ?.let { reason -> appendLine("Reason: $reason") }
            val actionTypeName = action.actionTypeName()
            appendLine("Action: $actionTypeName")
            appendLine()
            appendLine("Objectives:")
            objectives.forEach { objective ->
                appendLine(objective.commentLine())
            }
        }.trimEnd()

    private fun AiObjective<Session>.commentLine(): String {
        val decision = commentDecision(session)?.takeIf(String::isNotBlank)
        val reason = commentReason(session)?.takeIf(String::isNotBlank)
        val details = listOfNotNull(
            decision,
            reason,
        ).joinToString(" | ")
        val suffix = details
            .takeIf(String::isNotBlank)
            ?.let { details -> ": $details" }
            ?: ""
        return "$commentName (${status.commentName})$suffix"
    }

    private val AiObjectiveStatus.commentName: String
        get() = name.replaceFirstChar { character -> character.lowercase() }

    private fun AiObjective<Session>.createPhaseAction(): GameAction {
        val action = when (session.phase) {
            TurnPhase.Draft -> createDraftAction(session, random)
            TurnPhase.Attack -> createAttackAction(session, random)
            TurnPhase.Fortify -> createFortifyAction(session, random)
        }
        return action ?: error("Active objective $commentName did not create an action for ${session.phase}")
    }

    /**
     * Creates the phase-ending action used when no current objective can act.
     */
    private fun endPhase(): GameAction {
        return session.endPhaseAction()
    }
}
