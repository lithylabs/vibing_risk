package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds

interface GameHost {
    val state: StateFlow<GameState>

    fun submitAction(action: GameAction): GameActionResult

    fun updateConqueredMovedTroops(
        actionIndex: Int,
        movedTroops: Int,
    ): GameActionResult
}

sealed interface GameActionResult {
    data class Accepted(
        val gameState: GameState,
        val resolvedAction: GameAction?,
    ) : GameActionResult

    data class Rejected(
        val reason: String,
        val gameState: GameState,
    ) : GameActionResult
}

class LocalGameHost(
    initialGameState: GameState,
    private val mapConfig: MapConfig,
    private val aiScope: CoroutineScope? = null,
) : GameHost {
    private val _state = MutableStateFlow(initialGameState)
    override val state: StateFlow<GameState> = _state.asStateFlow()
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

    override fun updateConqueredMovedTroops(
        actionIndex: Int,
        movedTroops: Int,
    ): GameActionResult {
        val currentGameState = _state.value
        return runCatching {
            GameLogic.updateConqueredMovedTroops(
                gameState = currentGameState,
                actionIndex = actionIndex,
                movedTroops = movedTroops,
            )
        }.fold(
            onSuccess = { updatedGameState ->
                _state.value = updatedGameState
                GameActionResult.Accepted(
                    gameState = updatedGameState,
                    resolvedAction = updatedGameState.turns.lastOrNull()?.actions?.getOrNull(actionIndex),
                )
            },
            onFailure = { error ->
                GameActionResult.Rejected(
                    reason = error.message ?: "Invalid troop movement.",
                    gameState = currentGameState,
                )
            },
        )
    }

    private fun resolvedAction(
        previousGameState: GameState,
        updatedGameState: GameState,
    ): GameAction? {
        val previousTurn = previousGameState.turns.lastOrNull()
        val updatedSameTurn = updatedGameState.turns.firstOrNull { it.turnIndex == previousTurn?.turnIndex }
        if (previousTurn != null && updatedSameTurn != null && updatedSameTurn.actions.size > previousTurn.actions.size) {
            return updatedSameTurn.actions.last()
        }
        return updatedGameState.turns.lastOrNull()?.actions?.lastOrNull()
    }

    private fun continueAiTurns() {
        val scope = aiScope ?: return
        if (aiJob?.isActive == true || !isCurrentPlayerAi(_state.value)) {
            return
        }

        aiJob = scope.launch {
            while (isCurrentPlayerAi(_state.value)) {
                delay(700.milliseconds)
                val currentGameState = _state.value
                if (!isCurrentPlayerAi(currentGameState)) {
                    return@launch
                }

                val action = when (val step = RandomAi.nextStep(currentGameState, mapConfig)) {
                    is RandomAiStep.ApplyAction -> step.action
                    RandomAiStep.EndTurn -> GameAction.EndTurn(GameLogic.nextActionIndex(currentGameState))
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
        val currentGameState = _state.value
        return runCatching {
            when (action) {
                is GameAction.EndTurn -> GameLogic.endTurn(
                    gameState = currentGameState,
                    mapConfig = mapConfig,
                )

                else -> GameLogic.applyAction(
                    gameState = currentGameState,
                    mapConfig = mapConfig,
                    action = action,
                )
            }
        }.fold(
            onSuccess = { updatedGameState ->
                _state.value = updatedGameState
                GameActionResult.Accepted(
                    gameState = updatedGameState,
                    resolvedAction = resolvedAction(currentGameState, updatedGameState),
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
