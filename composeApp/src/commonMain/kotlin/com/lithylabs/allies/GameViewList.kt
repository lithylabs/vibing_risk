package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Stable read-only reference to a player-visible game timeline.
 *
 * The backing list is mutable and owned by the [GameClient]. UI/controller code must treat
 * [actions] as read-only and use lightweight event metadata to know when this stable reference
 * has changed.
 */
class GameViewList(initialUpdate: PlayerGameUpdate) {
    private val mutableActions: MutableList<GameAction> = initialUpdate.actions.toMutableList()
    private var mutableAuthoritativeGameView: GameView = initialUpdate.latestGameView
    var optimisticFromActionIndex: Int? = null
        private set

    val actions: List<GameAction>
        get() = mutableActions

    val authoritativeGameView: GameView
        get() = mutableAuthoritativeGameView

    var viewsChangedVersion: Int = 0
        private set

    val latestActionIndex: Int
        get() = mutableActions.lastOrNull()?.actionIndex ?: -1

    internal fun appendOptimisticView(step: GameViewStep): Boolean {
        println("appendOptimisticView: $step")
        val expectedActionIndex = latestActionIndex + 1
        val actionIndex = step.action.actionIndex
        check(actionIndex == expectedActionIndex) {
            "Expected optimistic action index $expectedActionIndex but got $actionIndex"
        }
        if (optimisticFromActionIndex == null) {
            optimisticFromActionIndex = actionIndex
        }
        mutableActions += step.action
        mutableAuthoritativeGameView = step.view
        viewsChangedVersion += 1
        return true
    }

    internal fun reconcileAuthoritative(update: PlayerGameUpdate): Boolean {
        val actions = update.actions
        require(actions.isNotEmpty()) { "Reconcile requires at least one action" }
        requireContiguousSorted(actions, "Authoritative")

        var changed = false
        actions.forEach { incomingAction ->
            val incomingActionIndex = incomingAction.actionIndex
            val existingAction = mutableActions.firstOrNull { action ->
                action.actionIndex == incomingActionIndex
            }
            when {
                existingAction != null -> {
                    check(existingAction == incomingAction) {
                        "Authoritative action $incomingActionIndex differs from local action"
                    }
                    val incomingActionIsUpdateLatest = incomingActionIndex == actions.last().actionIndex
                    check(!incomingActionIsUpdateLatest || incomingActionIndex != latestActionIndex || mutableAuthoritativeGameView == update.latestGameView) {
                        "Authoritative view $incomingActionIndex differs from local view"
                    }
                }

                incomingActionIndex == latestActionIndex + 1 -> {
                    mutableActions += incomingAction
                    changed = true
                }

                else -> error(
                    "Authoritative action $incomingActionIndex cannot be reconciled after latest $latestActionIndex"
                )
            }
        }

        val viewChanged = mutableAuthoritativeGameView != update.latestGameView
        mutableAuthoritativeGameView = update.latestGameView
        val previousOptimisticFromActionIndex = optimisticFromActionIndex
        optimisticFromActionIndex = advancedOptimisticFrom(actions.last().actionIndex)
        if (changed || viewChanged || optimisticFromActionIndex != previousOptimisticFromActionIndex) {
            viewsChangedVersion += 1
            return true
        }
        return false
    }

    internal fun reset(update: PlayerGameUpdate): Boolean {
        val actions = update.actions
        require(actions.isNotEmpty()) { "Reset requires at least one action" }
        requireContiguousSorted(actions, "Reset")
        val firstActionIndex = actions.first().actionIndex
        mutableActions.removeAll { action -> action.actionIndex >= firstActionIndex }
        mutableActions += actions
        mutableAuthoritativeGameView = update.latestGameView
        optimisticFromActionIndex = null
        viewsChangedVersion += 1
        return true
    }

    fun getGameView(actionIndex: Int): GameView? =
        reconstructGameView(actionIndex)

    private fun reconstructGameView(actionIndex: Int): GameView? {
        if (actionIndex == latestActionIndex) {
            return authoritativeGameView
        }
        if (actionIndex > latestActionIndex) {
            return null
        }
        return actions
            .asReversed()
            .filter { action -> action.actionIndex > actionIndex }
            .fold(authoritativeGameView as GameView?) { view, action ->
                view ?: return null
                GameActionApplier.reverseApplyAction(
                    gameView = view,
                    action = action,
                    previousAction = actions.lastOrNull { previousAction ->
                        previousAction.actionIndex < action.actionIndex
                    },
                )
            }
    }

    private fun advancedOptimisticFrom(lastAuthoritativeActionIndex: Int): Int? {
        val optimisticStart = optimisticFromActionIndex ?: return null
        if (lastAuthoritativeActionIndex < optimisticStart) {
            return optimisticStart
        }
        val nextOptimisticActionIndex = lastAuthoritativeActionIndex + 1
        return if (nextOptimisticActionIndex <= latestActionIndex) {
            nextOptimisticActionIndex
        } else {
            null
        }
    }

    private fun requireContiguousSorted(
        actions: List<GameAction>,
        label: String,
    ) {
        val isContiguousSorted = actions.zipWithNext().all { (first, second) ->
            second.actionIndex == first.actionIndex + 1
        }
        require(isContiguousSorted) {
            "$label actions must be contiguous and sorted"
        }
    }
}
