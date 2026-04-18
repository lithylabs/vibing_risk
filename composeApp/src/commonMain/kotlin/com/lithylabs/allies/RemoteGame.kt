package com.lithylabs.allies

import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.host.store.*
import com.lithylabs.allies.shared.game.logic.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.map.*
import com.lithylabs.allies.shared.game.model.player.*
import com.lithylabs.allies.shared.game.model.view.*
import kotlinx.coroutines.flow.*

class RemoteGame(
    playerIds: List<Int>,
    playerControllers: Map<Int, PlayerController>,
    private val mapConfig: MapConfig,
    override val gameId: String = "remote-stub",
    initialGameOverride: StoredGame? = null,
) : Game {
    private val gameStore = InMemoryGameStore()
    private val subscriptionHub = LocalGameSubscriptionHub()
    private val commandService = GameCommandService(
        gameStore = gameStore,
        gameSubscriptionHub = subscriptionHub,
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
                subscriptionHub.register(playerId, session)
            }
        }

    override fun submitAction(action: GameAction): GameActionResult {
        val previousSession = _activeSession.value
        val shouldPauseVisualUpdates = action is GameAction.EndTurn
        if (shouldPauseVisualUpdates) {
            previousSession.pauseVisualUpdates()
        }

        val response = submitActionToServer(action)
        if (response is GameActionResult.Accepted) {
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
        return response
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

    private fun submitActionToServer(action: GameAction): GameActionResult {
        // Future remote implementation will make the network request here.
        return commandService.submitAction(gameId, action)
    }

    internal constructor(
        initialGameState: GameState,
        mapConfig: MapConfig,
        gameId: String = "remote-stub",
    ) : this(
        playerIds = initialGameState.playerOrder,
        playerControllers = initialGameState.players.mapValues { (_, player) -> player.controller },
        mapConfig = mapConfig,
        gameId = gameId,
        initialGameOverride = StoredGame(
            id = gameId,
            initialGameState = initialGameState,
            gameState = initialGameState,
            actions = GameLogic.initialActions(initialGameState),
        ),
    )
}
