package com.lithylabs.allies.compose.screens.game.map

import androidx.compose.ui.graphics.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.pandulapeter.kubriko.manager.*

data class GameActionAnimationContext(
    val actions: List<GameAction>,
    val localPlayerId: String,
    val playbackSpeed: PlaybackSpeed,
    val previousGameView: GameView?,
    val currentGameView: GameView,
    val worldMapScene: WorldMapScene,
    val actorManager: ActorManager,
) {
    val animationDurationMillis: Float
        get() = playbackSpeed.aiActionDelay.inWholeMilliseconds.toFloat()

    fun previousOwnerId(countryId: String): String? = previousGameView?.map?.get(countryId)?.ownerId

    fun defenderBorderColorForConquer(action: GameAction.AttackCountry): Color? =
        previousOwnerId(action.defenderCountry)?.let(worldMapScene::darkColorForPlayer)

    fun playerIdForAction(action: GameAction): String = action.playerId
}
