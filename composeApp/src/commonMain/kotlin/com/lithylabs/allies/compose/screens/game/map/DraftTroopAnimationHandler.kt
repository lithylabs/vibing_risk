package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.feature.game.domain.state.*

class DraftTroopAnimationHandler : GameActionAnimationHandler {
    override fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    ) {
        if (action !is GameAction.AdjustDraftTroops || action.numberTroops <= 0) {
            return
        }

        if (context.playerIdForAction(action) == context.localPlayerId) {
            return
        }

        context.worldMapScene.createDraftTroopPopupActor(
            countryId = action.country,
            delta = action.numberTroops,
            animationDurationMillis = context.animationDurationMillis,
            onFinished = { actor -> context.actorManager.remove(actor) },
        )?.let { actor -> context.actorManager.add(actor) }
    }
}
