package com.lithylabs.allies.ui

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.ui.*

class TargetCountryAnimationHandler : GameActionAnimationHandler {
    private var currentActor: TargetCountryArrowActor? = null
    private var currentTarget: Pair<String, String>? = null

    override fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    ) {
        when (action) {
            is GameAction.TargetCountry -> showTarget(action, context)
            is GameAction.AttackCountry,
            is GameAction.EndAttack,
            is GameAction.EndTurn,
            is GameAction.StartTurn -> clearTarget(context)
            else -> Unit
        }
    }

    override fun updateUiState(
        uiState: UiState,
        context: GameActionAnimationContext,
    ) {
        val target = currentTarget ?: return
        if (uiState.selectedCountry != target.first || uiState.targetCountry != target.second) {
            clearTarget(context)
        }
    }

    private fun showTarget(
        action: GameAction.TargetCountry,
        context: GameActionAnimationContext,
    ) {
        val target = action.sourceCountry to action.targetCountry
        if (currentTarget == target && currentActor != null) {
            return
        }

        clearTarget(context)
        val actor = context.worldMapScene.createTargetCountryArrowActor(
            sourceCountryId = action.sourceCountry,
            targetCountryId = action.targetCountry,
        ) ?: return

        currentTarget = target
        currentActor = actor
        context.actorManager.add(actor)
    }

    private fun clearTarget(context: GameActionAnimationContext) {
        currentActor?.let { actor -> context.actorManager.remove(actor) }
        currentActor = null
        currentTarget = null
    }
}
