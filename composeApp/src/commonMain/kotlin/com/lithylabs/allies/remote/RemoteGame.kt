package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*

class RemoteGame(
    private val gameApi: GameApi,
    updateSubscriptionHub: UpdateSubscriptionHub,
    bootstrap: RemoteGameBootstrap,
    scope: CoroutineScope,
    mapConfig: MapConfig,
) : Game {
    private val connectionId = "remote-${bootstrap.gameId}-${bootstrap.playerId}"
    private val session = PlayerSessionController(
        playerId = bootstrap.playerId,
        initialView = bootstrap.initialView,
        initialSteps = bootstrap.initialSteps,
        scope = scope,
        mapConfig = mapConfig,
    )
    private var activeSessionListener: (PlayerSessionController) -> Unit = {}
    private var handoffListener: (HandoffState?) -> Unit = {}

    override val gameId: String = bootstrap.gameId
    override val requiresReadyHandoff: Boolean = false

    init {
        updateSubscriptionHub.registerConnection(connectionId, session)
        updateSubscriptionHub.subscribeToGame(connectionId, bootstrap.gameId, bootstrap.playerId)
    }

    override fun activeSessionController(): PlayerSessionController = session

    override fun sessionFor(playerId: Int): PlayerSessionController = session

    override fun submitAction(action: GameAction): GameActionResult {
        val result = gameApi.submitAction(
            GameServiceRequest.SubmitAction(
                gameId = gameId,
                action = action,
            )
        ).result
        if (result is GameActionResult.Accepted) {
            session.showLatest(markViewed = true)
        }
        return result
    }

    override fun clearHandoff() {
        handoffListener(null)
    }

    override fun setActiveSessionListener(listener: (PlayerSessionController) -> Unit) {
        activeSessionListener = listener
    }

    override fun setHandoffListener(listener: (HandoffState?) -> Unit) {
        handoffListener = listener
    }
}
