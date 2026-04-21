package com.lithylabs.allies.ui

import com.lithylabs.allies.shared.feature.game.domain.state.*

class FortifyRouteAnimationHandler : GameActionAnimationHandler {
    private var currentActor: FortifyRouteActor? = null
    private var currentTarget: Pair<String, String>? = null

    override fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    ) {
        when (action) {
            is GameAction.TargetFortifyCountry -> showRoute(action, context)
            is GameAction.CancelFortify,
            is GameAction.FortifyCountry,
            is GameAction.EndTurn,
            is GameAction.StartTurn -> clearRoute(context)
            else -> Unit
        }
    }

    private fun showRoute(
        action: GameAction.TargetFortifyCountry,
        context: GameActionAnimationContext,
    ) {
        val target = action.sourceCountry to action.targetCountry
        if (currentTarget == target && currentActor != null) {
            return
        }

        clearRoute(context)
        val actor = context.worldMapScene.createFortifyRouteActor(
            sourceCountryId = action.sourceCountry,
            targetCountryId = action.targetCountry,
        ) ?: return

        currentTarget = target
        currentActor = actor
        context.actorManager.add(actor)
    }

    private fun clearRoute(context: GameActionAnimationContext) {
        currentActor?.let { actor -> context.actorManager.remove(actor) }
        currentActor = null
        currentTarget = null
    }
}
