package com.lithylabs.allies.local

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

class RemoteGameReconciler {
    fun reconcile(
        existingSteps: List<GameStep>,
        actionIndex: Int,
        authoritativeActions: List<GameAction>,
    ): ReconciliationResult {
        require(existingSteps.isNotEmpty()) { "Cannot reconcile an empty game history." }
        require(authoritativeActions.isNotEmpty()) { "Cannot reconcile without authoritative actions." }

        val baseSteps = existingSteps.filter { step ->
            step.action.actionIndex < actionIndex
        }
        val trailingActions = existingSteps
            .filter { step ->
                step.action.actionIndex > actionIndex + authoritativeActions.size - 1
            }
            .map(GameStep::action)
        val rebuiltSteps = GameMgr.appendResolvedActions(
            existingSteps = baseSteps,
            resolvedActions = authoritativeActions + trailingActions,
        )
        val correctedRange = actionIndex until actionIndex + authoritativeActions.size
        return ReconciliationResult(
            rebuiltSteps = rebuiltSteps,
            correctedSteps = rebuiltSteps.filter { step ->
                step.action.actionIndex in correctedRange
            },
        )
    }
}

data class ReconciliationResult(
    val rebuiltSteps: List<GameStep>,
    val correctedSteps: List<GameStep>,
)
