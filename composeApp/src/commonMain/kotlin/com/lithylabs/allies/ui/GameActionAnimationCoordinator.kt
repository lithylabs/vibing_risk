package com.lithylabs.allies.ui

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.ui.*
import com.pandulapeter.kubriko.manager.*

class GameActionAnimationCoordinator(
    private val localPlayerId: Int,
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

    fun update(actions: List<GameAction>) {
        if (actions.size <= previousActionCount) {
            previousActionCount = actions.size
            return
        }

        val context = GameActionAnimationContext(
            actions = actions,
            localPlayerId = localPlayerId,
            worldMapScene = worldMapScene,
            actorManager = actorManager,
        )
        actions.drop(previousActionCount).forEach { action ->
            handlers.forEach { handler -> handler.handle(action, context) }
        }
        previousActionCount = actions.size
    }

    fun updateUiState(
        uiState: UiState,
        actions: List<GameAction>,
    ) {
        val context = GameActionAnimationContext(
            actions = actions,
            localPlayerId = localPlayerId,
            worldMapScene = worldMapScene,
            actorManager = actorManager,
        )
        handlers.forEach { handler -> handler.updateUiState(uiState, context) }
    }
}
