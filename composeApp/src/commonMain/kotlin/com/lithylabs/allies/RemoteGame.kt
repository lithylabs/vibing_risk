package com.lithylabs.allies

import com.lithylabs.allies.game.*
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
    private val sessions = mutableMapOf<Int, PlayerGameSession>()
    private val _activeSession = MutableStateFlow(sessionFor(initialGameState.currentPlayerId))
    override val activeSession: StateFlow<GameSession> = _activeSession.asStateFlow()
    private val _handoffState = MutableStateFlow<HandoffState?>(null)
    override val handoffState: StateFlow<HandoffState?> = _handoffState.asStateFlow()

    init {
        initialGameState.playerOrder.forEach { playerId -> sessionFor(playerId) }
    }

    override fun sessionFor(playerId: Int): GameSession =
        sessions.getOrPut(playerId) {
            PlayerGameSession(
                playerId = playerId,
                submitActionToGame = ::submitAction,
                initialActions = currentGame.actions,
            )
        }

    override fun submitAction(action: GameAction): GameActionResult {
        val previousGame = currentGame
        val response = submitActionToServer(action)
        if (response.result is GameActionResult.Accepted) {
            val newActions = response.game.actions.drop(previousGame.actions.size)
            broadcastGame(response.game, newActions)
        }
        return response.result
    }

    override fun broadcastGame(game: StoredGame, newActions: List<GameAction>) {
        if (newActions.isEmpty()) return

        currentGame = game
        val previousSession = _activeSession.value
        sessions.values.forEach { session -> session.receiveGameUpdate(game, newActions) }

        val latestActionIndex = game.actions.lastOrNull()?.actionIndex ?: previousSession.lastSeenActionIndex
        previousSession.markSeen(latestActionIndex)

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
