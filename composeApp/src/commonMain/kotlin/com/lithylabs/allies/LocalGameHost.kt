package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds

class LocalGameHost(
    initialGameState: GameState,
    private val mapConfig: MapConfig,
    override val scope: CoroutineScope,
) : GameHost {
    private val verificationState = MutableStateFlow(initialGameState)
    private val _actions = MutableStateFlow(GameLogic.initialActions(initialGameState))
    override val actions: StateFlow<List<GameAction>> = _actions.asStateFlow()
    private var aiJob: Job? = null

    init {
        continueAiTurns()
    }

    override fun submitAction(action: GameAction): GameActionResult {
        val result = applyHostAction(action)
        if (result is GameActionResult.Accepted) {
            continueAiTurns()
        }
        return result
    }

    private fun continueAiTurns() {
        if (aiJob?.isActive == true || !isCurrentPlayerAi(verificationState.value)) {
            return
        }

        aiJob = scope.launch {
            while (isCurrentPlayerAi(verificationState.value)) {
                delay(700.milliseconds)
                val currentGameState = verificationState.value
                if (!isCurrentPlayerAi(currentGameState)) {
                    return@launch
                }

                val action = when (val step = RandomAi.nextStep(currentGameState, mapConfig, actionHistory = _actions.value)) {
                    is RandomAiStep.ApplyAction -> step.action
                    RandomAiStep.EndTurn -> GameAction.EndTurn(GameLogic.nextActionIndex(_actions.value))
                }
                if (applyHostAction(action) is GameActionResult.Rejected) {
                    return@launch
                }
            }
        }
    }

    private fun isCurrentPlayerAi(gameState: GameState): Boolean {
        val currentState = GameLogic.projectCurrentState(gameState)
        return gameState.players.getValue(currentState.playerId).controller == PlayerController.RandomAi
    }

    private fun applyHostAction(action: GameAction): GameActionResult {
        val currentGameState = verificationState.value
        return runCatching {
            when (action) {
                is GameAction.EndTurn -> GameLogic.endTurnWithActions(
                    gameState = currentGameState,
                    mapConfig = mapConfig,
                    actionHistory = _actions.value,
                )

                else -> GameLogic.applyActionWithActions(
                    gameState = currentGameState,
                    mapConfig = mapConfig,
                    action = action,
                    actionHistory = _actions.value,
                )
            }
        }.fold(
            onSuccess = { applied ->
                verificationState.value = applied.gameState
                _actions.value = _actions.value + applied.actions
                GameActionResult.Accepted(
                    gameState = applied.gameState,
                    resolvedAction = applied.actions.lastOrNull(),
                )
            },
            onFailure = { error ->
                GameActionResult.Rejected(
                    reason = error.message ?: "Invalid action.",
                    gameState = currentGameState,
                )
            },
        )
    }
}
