package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*

class GameController(
    private val clientGameService: ClientGameService,
    private val gameId: String,
    private val playerIds: List<Int>,
    private val scope: CoroutineScope,
) : PlayerSessionController.Coordinator {
    private val updateListener = object : UpdateListener {
        override fun receive(message: UpdateMessage) {
            val update = (message as? GameUpdateMessage)?.update ?: return
            sessionsByPlayerId[update.playerId]?.receive(message)
        }
    }
    private val joinedGameState: JoinedGameState = clientGameService.joinGame(gameId, playerIds, updateListener)
    val worldMap: MapConfig = joinedGameState.mapConfig
    private val sessionsByPlayerId: MutableMap<Int, PlayerSessionController>
    private var activeSessionController: PlayerSessionController
    val mapController: MapController
    val hudController: HudController

    override val requiresReadyHandoff: Boolean
        get() = sessionsByPlayerId.size > 1

    init {
        sessionsByPlayerId = joinedGameState.playerSteps.mapValuesTo(mutableMapOf()) { (playerId, steps) ->
            PlayerSessionController(
                playerId = playerId,
                initialView = steps.lastOrNull()?.view ?: error("Missing initial view for player $playerId"),
                initialSteps = steps,
                scope = scope,
                mapConfig = worldMap,
            )
        }
        activeSessionController = sessionsByPlayerId[joinedGameState.activePlayerId]
            ?: sessionsByPlayerId.getValue(playerIds.first())
        mapController = MapController(activeSessionController)
        hudController = HudController(activeSessionController)
        sessionsByPlayerId.values.forEach(::bindSession)
        activeSessionController.activate()
    }

    fun dispose() {
        clientGameService.leaveGame(gameId, playerIds)
        mapController.dispose()
        hudController.dispose()
    }

    override fun submitAction(action: GameAction): GameActionResult {
        if (!clientGameService.submitAction(gameId, action)) {
            return GameActionResult.Rejected("Action was rejected")
        }
        synchronizeSessions(markActiveViewed = true)
        return GameActionResult.Accepted(action)
    }

    override fun clearHandoff() {
        synchronizeSessions(markActiveViewed = true)
    }

    private fun bindSession(sessionController: PlayerSessionController) {
        sessionController.bindCoordinator(this)
    }

    private fun synchronizeSessions(markActiveViewed: Boolean) {
        val currentSession = activeSessionController
        val nextPlayerId = currentSession.latestCurrentPlayerId
        if (nextPlayerId == currentSession.playerId) {
            currentSession.showLatest(markViewed = markActiveViewed)
            return
        }

        val nextSession = sessionsByPlayerId[nextPlayerId] ?: run {
            currentSession.showLatest(markViewed = markActiveViewed)
            return
        }
        nextSession.setHandoffState(
            HandoffState(
                playerId = nextPlayerId,
                fromActionIndex = nextSession.lastViewedStep + 1,
                toActionIndex = nextSession.latestActionIndex,
            )
        )
        if (activeSessionController !== nextSession) {
            activeSessionController = nextSession
            mapController.attachSession(nextSession)
            hudController.attachSession(nextSession)
            nextSession.activate()
        }
    }
}
