package com.lithylabs.allies.ui

import androidx.compose.ui.graphics.*
import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.pandulapeter.kubriko.manager.*

data class GameActionAnimationContext(
    val actions: List<GameAction>,
    val localPlayerId: Int,
    val playbackSpeed: PlaybackSpeed,
    val previousGameView: GameView?,
    val currentGameView: GameView,
    val worldMapScene: WorldMapScene,
    val actorManager: ActorManager,
) {
    val animationDurationMillis: Float
        get() = playbackSpeed.aiActionDelay.inWholeMilliseconds.toFloat()

    fun previousOwnerId(countryId: String): Int? = previousGameView?.map?.get(countryId)?.ownerId

    fun defenderBorderColorForConquer(action: GameAction.AttackCountry): Color? =
        previousOwnerId(action.defenderCountry)?.let(worldMapScene::darkColorForPlayer)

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
