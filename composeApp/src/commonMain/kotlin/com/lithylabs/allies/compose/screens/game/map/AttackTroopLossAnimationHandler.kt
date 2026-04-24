package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.feature.game.domain.state.*

class AttackTroopLossAnimationHandler : GameActionAnimationHandler {
    override fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    ) {
        if (action !is GameAction.AttackCountry) {
            return
        }

        showLoss(
            countryId = action.attackerCountry,
            lossCount = action.attackerLosses,
            context = context,
        )
        showLoss(
            countryId = action.defenderCountry,
            lossCount = action.defenderLosses,
            context = context,
        )
    }

    private fun showLoss(
        countryId: String,
        lossCount: Int,
        context: GameActionAnimationContext,
    ) {
        if (lossCount <= 0) {
            return
        }

        context.worldMapScene.createDraftTroopPopupActor(
            countryId = countryId,
            delta = -lossCount,
            animationDurationMillis = context.animationDurationMillis,
            onFinished = { actor -> context.actorManager.remove(actor) },
        )?.let { actor -> context.actorManager.add(actor) }
    }
}
