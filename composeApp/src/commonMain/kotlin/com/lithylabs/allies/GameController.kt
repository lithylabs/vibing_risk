package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.flow.*

class GameController(
    private val game: Game,
) : PlayerSessionController.Coordinator {
    private val _activeSessionController = MutableStateFlow(game.activeSessionController())
    val activeSessionController: StateFlow<PlayerSessionController> = _activeSessionController.asStateFlow()

    override val requiresReadyHandoff: Boolean
        get() = game.requiresReadyHandoff

    init {
        bindSession(_activeSessionController.value)
        game.setActiveSessionListener { sessionController ->
            bindSession(sessionController)
            _activeSessionController.value = sessionController
            sessionController.activate()
        }
        game.setHandoffListener { handoffState ->
            if (handoffState == null) {
                _activeSessionController.value.setHandoffState(null)
            } else {
                val sessionController = game.sessionFor(handoffState.playerId)
                bindSession(sessionController)
                sessionController.setHandoffState(handoffState)
            }
        }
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
