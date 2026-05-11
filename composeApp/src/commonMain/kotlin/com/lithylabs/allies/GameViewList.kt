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

    val steps: List<GameViewStep>
        get() = mutableSteps

    var viewsChangedVersion: Int = 0
        private set

    val latestActionIndex: Int
        get() = mutableSteps.lastOrNull()?.action?.actionIndex ?: -1

    internal fun append(newSteps: List<GameViewStep>) {
        if (newSteps.isEmpty()) {
            return
        }
        mutableSteps += newSteps
        viewsChangedVersion += 1
    }

    internal fun replaceFrom(
        actionIndex: Int,
        newSteps: List<GameViewStep>,
    ) {
        mutableSteps.removeAll { step -> step.action.actionIndex >= actionIndex }
        mutableSteps += newSteps.sortedBy { step -> step.action.actionIndex }
        viewsChangedVersion += 1
    }
}
