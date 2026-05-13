package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.feature.game.domain.state.*

class PlayerStartAnimationHandler : GameActionAnimationHandler {
    override fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    ) {
        val playerId = when (action) {
            is GameAction.StartGame -> action.playerId
            is GameAction.EndTurn -> context.currentGameView.currentPlayerId
            else -> return
        }
        if (playerId == context.localPlayerId) {
            return
        }

        context.worldMapScene.createPlayerStartActor(
            playerId = playerId,
            isLocalPlayer = false,
            animationDurationMillis = context.animationDurationMillis,
            onFinished = { actor -> context.actorManager.remove(actor) },
        )?.let { actor -> context.actorManager.add(actor) }
    }
}
