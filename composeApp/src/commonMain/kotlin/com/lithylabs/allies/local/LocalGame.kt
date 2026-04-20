package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.host.store.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.view.*
import kotlinx.coroutines.flow.*

class LocalGame(
    playerIds: List<Int>,
    playerControllers: Map<Int, PlayerController>,
    private val mapConfig: MapConfig,
    override val gameId: String = "local",
    initialGameOverride: GameEntity? = null,
) : Game {
    private val gameStore = InMemoryGameStore()
    private val updateSubscriptionHub = LocalUpdateSubscriptionHub()
    private val commandService = GameCommandService(
        gameStore = gameStore,
        updateSubscriptionHub = updateSubscriptionHub,
        mapConfig = mapConfig,
    )
    private val initialGame = initialGameOverride ?: commandService.createGame(
        gameId = gameId,
        playerIds = playerIds,
        playerControllers = playerControllers,
    )
    private val storedInitialGame = initialGame.also(gameStore::storeGame)
    private val sessions = mutableMapOf<Int, GameSession>()
    private val _activeSession = MutableStateFlow(sessionFor(storedInitialGame.gameState.currentPlayerId))
    override val activeSession: StateFlow<GameSession> = _activeSession.asStateFlow()
    private val _handoffState = MutableStateFlow<HandoffState?>(null)
    override val handoffState: StateFlow<HandoffState?> = _handoffState.asStateFlow()
    override val requiresReadyHandoff: Boolean =
        storedInitialGame.gameState.players.values.count { it.playerType == PlayerType.Human } > 1

    init {
        storedInitialGame.gameState.playerOrder.forEach { playerId -> sessionFor(playerId) }
    }

    override fun sessionFor(playerId: Int): GameSession =
        sessions.getOrPut(playerId) {
            GameSession(
                playerId = playerId,
                submitActionToGame = ::submitAction,
                initialView = gameStore.getGame(gameId).gameState.toView(playerId),
                initialSteps = gameStore.getGame(gameId).toSteps(playerId),
            ).also { session ->
                val connectionId = "local-$gameId-$playerId"
                updateSubscriptionHub.registerConnection(connectionId, session)
                updateSubscriptionHub.subscribeToGame(connectionId, gameId, playerId)
            }
        }

    override fun submitAction(action: GameAction): GameActionResult {
        val previousSession = _activeSession.value
        val shouldPauseVisualUpdates = action is GameAction.EndTurn
        if (shouldPauseVisualUpdates) {
            previousSession.pauseVisualUpdates()
        }

        val result = commandService.submitAction(gameId, action)
        if (result is GameActionResult.Accepted) {
            val updatedGame = gameStore.getGame(gameId)
            val latestActionIndex = updatedGame.actions.lastOrNull()?.actionIndex ?: previousSession.lastSeenActionIndex
            if (shouldPauseVisualUpdates) {
                switchSessionAfterEndTurn(updatedGame, previousSession, latestActionIndex)
            } else {
                previousSession.showLatest(markSeen = true)
            }
        }

        if (shouldPauseVisualUpdates) {
            previousSession.resumeVisualUpdates()
        }
        return result
    }

    private fun switchSessionAfterEndTurn(
        game: GameEntity,
        previousSession: GameSession,
        latestActionIndex: Int,
    ) {
        val nextPlayerId = game.gameState.currentPlayerId
        val nextPlayer = game.gameState.players.getValue(nextPlayerId)
        if (nextPlayer.playerType == PlayerType.Human && previousSession.playerId != nextPlayerId) {
            val nextSession = sessionFor(nextPlayerId)
            _handoffState.value = HandoffState(
                playerId = nextPlayerId,
                fromActionIndex = nextSession.lastSeenActionIndex + 1,
                toActionIndex = latestActionIndex,
            )
            _activeSession.value = nextSession
        }
    }

    override fun clearHandoff() {
        _handoffState.value = null
    }

    internal constructor(
        initialGameState: GameState,
        mapConfig: MapConfig,
        gameId: String = "local",
    ) : this(
        playerIds = initialGameState.playerOrder,
        playerControllers = initialGameState.players.mapValues { (_, player) -> player.controller },
        mapConfig = mapConfig,
        gameId = gameId,
        initialGameOverride = initialGameEntity(
            gameId = gameId,
            initialGameState = initialGameState,
        ),
    )

    companion object {
        private fun initialGameEntity(
            gameId: String,
            initialGameState: GameState,
        ): GameEntity {
            val initialActions = GameLogic.initialActions(initialGameState)
            return GameEntity(
                id = gameId,
                initialGameState = initialGameState,
                steps = initialActions.mapIndexed { index, action ->
                    GameStep(
                        action = action,
                        gameState = GameLogic.projectActions(
                            initialGameState = initialGameState,
                            actions = initialActions.take(index + 1),
                        ),
                    )
                },
            )
        }
    }
}
