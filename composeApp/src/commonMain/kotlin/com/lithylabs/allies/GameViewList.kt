package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Stable read-only reference to a player-visible game timeline.
 *
 * The backing list is mutable and owned by the [GameClient]. UI/controller code must treat
 * [steps] as read-only and use lightweight event metadata to know when this stable reference
 * has changed.
 */
class GameViewList(initialSteps: List<GameViewStep>) {
    private val mutableSteps: MutableList<GameViewStep> = initialSteps.toMutableList()
    private val mutableActions: MutableList<GameAction> = initialSteps.mapTo(mutableListOf()) { step -> step.action }
    private var mutableDisplayedStep: GameViewStep = initialSteps.lastOrNull()
        ?: error("GameViewList requires at least one step")
    var optimisticFromActionIndex: Int? = null
        private set

    val steps: List<GameViewStep>
        get() = mutableSteps

    val actions: List<GameAction>
        get() = mutableActions

    val displayedView: GameView
        get() = mutableDisplayedStep.view

    val displayedActionIndex: Int
        get() = mutableDisplayedStep.action.actionIndex

    var viewsChangedVersion: Int = 0
        private set

    val latestActionIndex: Int
        get() = mutableSteps.lastOrNull()?.action?.actionIndex ?: -1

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
        mutableSteps += step
        mutableActions += step.action
        viewsChangedVersion += 1
        return true
    }

    internal fun reconcileAuthoritative(steps: List<GameViewStep>): Boolean {
        require(steps.isNotEmpty()) { "Reconcile requires at least one step" }
        requireContiguousSorted(steps, "Authoritative")

        var changed = false
        steps.forEach { incomingStep ->
            val incomingActionIndex = incomingStep.action.actionIndex
            val existingStep = mutableSteps.firstOrNull { step ->
                step.action.actionIndex == incomingActionIndex
            }
            when {
                existingStep != null -> check(existingStep == incomingStep) {
                    "Authoritative step $incomingActionIndex differs from local view"
                }

                incomingActionIndex == latestActionIndex + 1 -> {
                    mutableSteps += incomingStep
                    mutableActions += incomingStep.action
                    changed = true
                }

                else -> error(
                    "Authoritative step $incomingActionIndex cannot be reconciled after latest $latestActionIndex"
                )
            }
        }

        val previousOptimisticFromActionIndex = optimisticFromActionIndex
        optimisticFromActionIndex = advancedOptimisticFrom(steps.last().action.actionIndex)
        if (changed || optimisticFromActionIndex != previousOptimisticFromActionIndex) {
            viewsChangedVersion += 1
            return true
        }
        return false
    }

    internal fun reset(steps: List<GameViewStep>): Boolean {
        require(steps.isNotEmpty()) { "Reset requires at least one step" }
        requireContiguousSorted(steps, "Reset")
        val firstActionIndex = steps.first().action.actionIndex
        mutableSteps.removeAll { step -> step.action.actionIndex >= firstActionIndex }
        mutableActions.removeAll { action -> action.actionIndex >= firstActionIndex }
        mutableSteps += steps
        mutableActions += steps.map { step -> step.action }
        mutableDisplayedStep = mutableSteps.last()
        optimisticFromActionIndex = null
        viewsChangedVersion += 1
        return true
    }

    internal fun setDisplayActionIndex(actionIndex: Int): Boolean {
        val displayedStep = mutableSteps.lastOrNull { step -> step.action.actionIndex <= actionIndex }
            ?: return false
        mutableDisplayedStep = displayedStep
        return true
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
        steps: List<GameViewStep>,
        label: String,
    ) {
        val isContiguousSorted = steps.zipWithNext().all { (first, second) ->
            second.action.actionIndex == first.action.actionIndex + 1
        }
        require(isContiguousSorted) {
            "$label steps must be contiguous and sorted"
        }
    }
}
