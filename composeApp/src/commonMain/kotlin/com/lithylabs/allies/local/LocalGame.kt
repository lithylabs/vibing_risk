package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*

class LocalGame(
    playerIds: List<Int>,
    playerControllers: Map<Int, PlayerController>,
    private val mapConfig: MapConfig,
    private val scope: CoroutineScope,
    override val gameId: String = "local",
) : Game {
    private val gameStore = InMemoryGameStore()
    private val updateSubscriptionHub = LocalUpdateSubscriptionHub()
    private val commandService = GameService(
        gameStore = gameStore,
        updateSubscriptionHub = updateSubscriptionHub,
        mapConfig = mapConfig,
    )
    private val storedInitialGame = commandService.createGame(
        gameId = gameId,
        playerIds = playerIds,
        playerControllers = playerControllers,
    )
    private val sessions = mutableMapOf<Int, PlayerSessionController>()
    private var activeSession = sessionFor(storedInitialGame.gameState.currentPlayerId)
    private var handoffState: HandoffState? = null
    private var activeSessionListener: (PlayerSessionController) -> Unit = {}
    private var handoffListener: (HandoffState?) -> Unit = {}
    override val requiresReadyHandoff: Boolean =
        storedInitialGame.gameState.players.values.count { it.playerType == PlayerType.Human } > 1

    init {
        storedInitialGame.gameState.playerOrder.forEach { playerId -> sessionFor(playerId) }
    }

    override fun activeSessionController(): PlayerSessionController = activeSession

    override fun sessionFor(playerId: Int): PlayerSessionController =
        sessions.getOrPut(playerId) {
            PlayerSessionController(
                playerId = playerId,
                initialView = GameMgr.convertToView(gameStore.getGame(gameId).gameState, playerId),
                initialSteps = gameStore.getGame(gameId).toSteps(playerId),
                scope = scope,
                mapConfig = mapConfig,
            ).also { session ->
                val connectionId = "local-$gameId-$playerId"
                updateSubscriptionHub.registerConnection(connectionId, session)
                updateSubscriptionHub.subscribeToGame(connectionId, gameId, playerId)
            }
        }

    override fun submitAction(action: GameAction): GameActionResult {
        val previousSession = activeSession
        val shouldPauseVisualUpdates = action is GameAction.EndTurn
        if (shouldPauseVisualUpdates) {
            previousSession.pauseVisualUpdates()
        }

        val result = commandService.submitAction(gameId, action)
        if (result is GameActionResult.Accepted) {
            val updatedGame = gameStore.getGame(gameId)
            val latestActionIndex = updatedGame.actions.lastOrNull()?.actionIndex ?: previousSession.lastViewedStep
            if (shouldPauseVisualUpdates) {
                switchSessionAfterEndTurn(updatedGame, previousSession, latestActionIndex)
            } else {
                previousSession.showLatest(markViewed = true)
            }
        }

        if (shouldPauseVisualUpdates) {
            previousSession.resumeVisualUpdates()
        }
        return result
    }

    private fun switchSessionAfterEndTurn(
        game: GameEntity,
        previousSession: PlayerSessionController,
        latestActionIndex: Int,
    ) {
        val nextPlayerId = game.gameState.currentPlayerId
        val nextPlayer = game.gameState.players.getValue(nextPlayerId)
        if (nextPlayer.playerType == PlayerType.Human && previousSession.playerId != nextPlayerId) {
            val nextSession = sessionFor(nextPlayerId)
            handoffState = HandoffState(
                playerId = nextPlayerId,
                fromActionIndex = nextSession.lastViewedStep + 1,
                toActionIndex = latestActionIndex,
            )
            handoffListener(handoffState)
            activeSession = nextSession
            activeSessionListener(nextSession)
        }
    }

    override fun clearHandoff() {
        handoffState = null
        handoffListener(null)
    }

    override fun setActiveSessionListener(listener: (PlayerSessionController) -> Unit) {
        activeSessionListener = listener
    }

    override fun setHandoffListener(listener: (HandoffState?) -> Unit) {
        handoffListener = listener
    }
}
