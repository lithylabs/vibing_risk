package com.lithylabs.allies.ui

import com.lithylabs.allies.shared.feature.game.domain.state.*

class PlayerStartAnimationHandler : GameActionAnimationHandler {
    override fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    ) {
        if (action !is GameAction.StartTurn) {
            return
        }

        context.worldMapScene.createPlayerStartActor(
            playerId = action.playerId,
            isLocalPlayer = action.playerId == context.localPlayerId,
            animationDurationMillis = context.animationDurationMillis,
            onFinished = { actor -> context.actorManager.remove(actor) },
        )?.let { actor -> context.actorManager.add(actor) }
    }
}
