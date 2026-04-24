package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.feature.game.domain.state.*

class AttackSelectionHoldAnimationHandler : GameActionAnimationHandler {
    override fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    ) {
        if (action !is GameAction.AttackCountry) {
            return
        }
        if (context.playerIdForAction(action) == context.localPlayerId) {
            return
        }

        val actor = context.worldMapScene.createAttackSelectionHoldActor(
            attackerCountryId = action.attackerCountry,
            defenderCountryId = action.defenderCountry,
            targetBorderColor = if (action.conquered) {
                context.defenderBorderColorForConquer(action)
            } else {
                null
            },
            animationDurationMillis = context.animationDurationMillis,
            onFinished = { finishedActor -> context.actorManager.remove(finishedActor) },
        )
        context.actorManager.add(actor)
    }
}
