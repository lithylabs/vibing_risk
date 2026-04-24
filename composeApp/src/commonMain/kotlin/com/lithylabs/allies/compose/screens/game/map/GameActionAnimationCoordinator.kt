package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.ui.*
import com.pandulapeter.kubriko.manager.*

class GameActionAnimationCoordinator(
    private val localPlayerId: Int,
    private val playbackSpeed: PlaybackSpeed,
    private val worldMapScene: WorldMapScene,
    private val actorManager: ActorManager,
    private val handlers: List<GameActionAnimationHandler> = listOf(
        PlayerStartAnimationHandler(),
        DraftTroopAnimationHandler(),
        AttackSelectionHoldAnimationHandler(),
        AttackTroopLossAnimationHandler(),
        TargetCountryAnimationHandler(),
        FortifyRouteAnimationHandler(),
    ),
    initialActionCount: Int = 0,
) {
    private var previousActionCount = initialActionCount
    private var previousGameView: GameView? = null

    fun update(
        currentGameView: GameView,
        actions: List<GameAction>,
    ) {
        if (actions.size <= previousActionCount) {
            previousActionCount = actions.size
            previousGameView = currentGameView
            return
        }

        val context = GameActionAnimationContext(
            actions = actions,
            localPlayerId = localPlayerId,
            playbackSpeed = playbackSpeed,
            previousGameView = previousGameView,
            currentGameView = currentGameView,
            worldMapScene = worldMapScene,
            actorManager = actorManager,
        )
        actions.drop(previousActionCount).forEach { action ->
            handlers.forEach { handler -> handler.handle(action, context) }
        }
        previousActionCount = actions.size
        previousGameView = currentGameView
    }

    fun updateUiState(
        uiState: UiState,
        actions: List<GameAction>,
    ) {
        val context = GameActionAnimationContext(
            actions = actions,
            localPlayerId = localPlayerId,
            playbackSpeed = playbackSpeed,
            previousGameView = previousGameView,
            currentGameView = previousGameView ?: return,
            worldMapScene = worldMapScene,
            actorManager = actorManager,
        )
        handlers.forEach { handler -> handler.updateUiState(uiState, context) }
    }
}
