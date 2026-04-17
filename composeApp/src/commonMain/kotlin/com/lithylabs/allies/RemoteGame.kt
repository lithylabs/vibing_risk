package com.lithylabs.allies

import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.host.store.*
import com.lithylabs.allies.shared.game.logic.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.map.*
import com.lithylabs.allies.shared.game.model.player.*
import kotlinx.coroutines.flow.*

class RemoteGame(
    initialGameState: GameState,
    private val mapConfig: MapConfig,
    override val gameId: String = "remote-stub",
) : Game, GameBroadcaster {
    private var currentGame = StoredGame(
        id = gameId,
        gameState = initialGameState,
        actions = GameLogic.initialActions(initialGameState),
    )
    private val sessions = mutableMapOf<Int, GameSession>()
    private val _activeSession = MutableStateFlow(sessionFor(initialGameState.currentPlayerId))
    override val activeSession: StateFlow<GameSession> = _activeSession.asStateFlow()
    private val _handoffState = MutableStateFlow<HandoffState?>(null)
    override val handoffState: StateFlow<HandoffState?> = _handoffState.asStateFlow()
    override val requiresReadyHandoff: Boolean =
        initialGameState.players.values.count { it.playerType == PlayerType.Human } > 1

    init {
        initialGameState.playerOrder.forEach { playerId -> sessionFor(playerId) }
    }

    override fun sessionFor(playerId: Int): GameSession =
        sessions.getOrPut(playerId) {
            GameSession(
                playerId = playerId,
                submitActionToGame = ::submitAction,
                initialGameState = currentGame.gameState,
                initialActions = currentGame.actions,
            )
        }

    override fun submitAction(action: GameAction): GameActionResult {
        val previousSession = _activeSession.value
        val shouldPauseVisualUpdates = action is GameAction.EndTurn
        if (shouldPauseVisualUpdates) {
            previousSession.pauseVisualUpdates()
        }

        val previousGame = currentGame
        val response = submitActionToServer(action)
        if (response.result is GameActionResult.Accepted) {
            val newActions = response.game.actions.drop(previousGame.actions.size)
            broadcastGame(response.game, newActions)
            val latestActionIndex = response.game.actions.lastOrNull()?.actionIndex ?: previousSession.lastSeenActionIndex
            if (shouldPauseVisualUpdates) {
                switchSessionAfterEndTurn(response.game, previousSession, latestActionIndex)
            } else {
                previousSession.showLatest(markSeen = true)
            }
        }

        if (shouldPauseVisualUpdates) {
            previousSession.resumeVisualUpdates()
        }
        return response.result
    }

    override fun broadcastGame(game: StoredGame, newActions: List<GameAction>) {
        if (newActions.isEmpty()) return

        currentGame = game
        sessions.values.forEach { session -> session.receiveGameUpdate(game) }
    }

    private fun switchSessionAfterEndTurn(
        game: StoredGame,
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

    private fun submitActionToServer(action: GameAction): GameHostResult {
        // Future remote implementation will make the network request here.
        return GameHost.submitAction(
            game = currentGame,
            mapConfig = mapConfig,
            action = action,
        )
    }
}
