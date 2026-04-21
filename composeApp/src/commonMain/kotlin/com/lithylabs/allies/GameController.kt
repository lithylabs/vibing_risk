package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

class GameController(
    private val game: Game,
) : PlayerSessionController.Coordinator {
    private var activeSessionController = game.activeSessionController()
    val mapController = MapController(activeSessionController)
    val hudController = HudController(activeSessionController)

    override val requiresReadyHandoff: Boolean
        get() = game.requiresReadyHandoff

    init {
        bindSession(activeSessionController)
        game.setActiveSessionListener { sessionController ->
            bindSession(sessionController)
            activeSessionController = sessionController
            mapController.attachSession(sessionController)
            hudController.attachSession(sessionController)
            sessionController.activate()
        }
        game.setHandoffListener { handoffState ->
            if (handoffState == null) {
                activeSessionController.setHandoffState(null)
            } else {
                val sessionController = game.sessionFor(handoffState.playerId)
                bindSession(sessionController)
                sessionController.setHandoffState(handoffState)
            }
        }
    }

    fun dispose() {
        mapController.dispose()
        hudController.dispose()
    }

    override fun submitAction(action: GameAction): GameActionResult =
        game.submitAction(action)

    override fun clearHandoff() {
        game.clearHandoff()
    }

    private fun bindSession(sessionController: PlayerSessionController) {
        sessionController.bindCoordinator(this)
    }
}
