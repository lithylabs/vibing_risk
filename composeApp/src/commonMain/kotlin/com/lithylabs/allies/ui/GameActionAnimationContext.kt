package com.lithylabs.allies.ui

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.pandulapeter.kubriko.manager.*

data class GameActionAnimationContext(
    val actions: List<GameAction>,
    val localPlayerId: Int,
    val worldMapScene: WorldMapScene,
    val actorManager: ActorManager,
) {
    fun playerIdForAction(action: GameAction): Int? {
        var playerId: Int? = null
        actions.forEach { candidate ->
            if (candidate is GameAction.StartTurn) {
                playerId = candidate.playerId
            }
            if (candidate.actionIndex == action.actionIndex) {
                return playerId
            }
        }
        return null
    }
}
