package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.service.*
import kotlinx.coroutines.flow.*

class GameSession(
    val playerId: Int,
    private val submitActionToGame: (GameAction) -> GameActionResult,
    initialView: GameView,
    initialSteps: List<GameViewStep>,
) : UpdateListener {
    private val _steps = MutableStateFlow(initialSteps)
    private val _gameView = MutableStateFlow(initialSteps.lastOrNull()?.view ?: initialView)
    private var visualUpdatesPaused = false
    private var latestSteps = initialSteps

    val steps: StateFlow<List<GameViewStep>> = _steps.asStateFlow()
    val gameView: StateFlow<GameView> = _gameView.asStateFlow()
    var lastSeenActionIndex: Int = initialSteps.lastOrNull()?.action?.actionIndex ?: -1
        private set
    val visibleActionIndex: Int
        get() = _steps.value.lastOrNull()?.action?.actionIndex ?: -1
    val latestActionIndex: Int
        get() = latestSteps.lastOrNull()?.action?.actionIndex ?: -1

    fun submitAction(action: GameAction): GameActionResult =
        submitActionToGame(action)

    fun markSeen(actionIndex: Int) {
        lastSeenActionIndex = maxOf(lastSeenActionIndex, actionIndex)
    }

    override fun receive(message: UpdateMessage) {
        val update = (message as? GameUpdateMessage)?.update ?: return
        if (update.playerId != playerId || update.steps.isEmpty()) {
            return
        }
        latestSteps = latestSteps + update.steps
    }

    fun pauseVisualUpdates() {
        visualUpdatesPaused = true
    }

    fun resumeVisualUpdates() {
        visualUpdatesPaused = false
    }

    fun showLatest(markSeen: Boolean) {
        if (visualUpdatesPaused) return

        showThrough(latestActionIndex)
        if (markSeen) {
            markSeen(latestActionIndex)
        }
    }

    fun hasUnseenActions(): Boolean =
        visibleActionIndex < latestActionIndex

    fun advanceVisibleAction(): Int? {
        if (!hasUnseenActions()) {
            return null
        }

        val nextActionIndex = visibleActionIndex + 1
        showThrough(nextActionIndex)
        return nextActionIndex
    }

    private fun showThrough(actionIndex: Int) {
        val visibleSteps = latestSteps.filter { step -> step.action.actionIndex <= actionIndex }
        _gameView.value = if (actionIndex >= latestActionIndex) {
            latestSteps.lastOrNull()?.view ?: _gameView.value
        } else {
            visibleSteps.lastOrNull()?.view ?: _gameView.value
        }
        _steps.value = visibleSteps
    }
}
