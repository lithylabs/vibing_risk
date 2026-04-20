package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.api.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.service.*
import kotlinx.coroutines.flow.*

class RemoteGame(
    private val gameApi: GameApi,
    updateSubscriptionHub: UpdateSubscriptionHub,
    bootstrap: RemoteGameBootstrap,
) : Game {
    private val connectionId = "remote-${bootstrap.gameId}-${bootstrap.playerId}"
    private val session = GameSession(
        playerId = bootstrap.playerId,
        submitActionToGame = ::submitAction,
        initialView = bootstrap.initialView,
        initialSteps = bootstrap.initialSteps,
    )
    private val _activeSession = MutableStateFlow(session)
    private val _handoffState = MutableStateFlow<HandoffState?>(null)

    override val gameId: String = bootstrap.gameId
    override val activeSession: StateFlow<GameSession> = _activeSession.asStateFlow()
    override val handoffState: StateFlow<HandoffState?> = _handoffState.asStateFlow()
    override val requiresReadyHandoff: Boolean = false

    init {
        updateSubscriptionHub.registerConnection(connectionId, session)
        updateSubscriptionHub.subscribeToGame(connectionId, bootstrap.gameId, bootstrap.playerId)
    }

    override fun sessionFor(playerId: Int): GameSession = session

    override fun submitAction(action: GameAction): GameActionResult {
        val result = gameApi.submitAction(
            SubmitActionRpcRequest(
                gameId = gameId,
                action = action,
            )
        ).result
        if (result is GameActionResult.Accepted) {
            session.showLatest(markSeen = true)
        }
        return result
    }

    override fun clearHandoff() {
        _handoffState.value = null
    }
}