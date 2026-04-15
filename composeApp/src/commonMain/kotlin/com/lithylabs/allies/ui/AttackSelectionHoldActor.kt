package com.lithylabs.allies.ui

import androidx.compose.ui.graphics.drawscope.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class AttackSelectionHoldActor(
    geometry: WorldMapGeometry,
    private val attackerCountryId: String,
    private val defenderCountryId: String,
    private val worldMapScene: WorldMapScene,
    private val onFinished: (AttackSelectionHoldActor) -> Unit,
) : Visible, Dynamic {
    companion object {
        private const val HOLD_DURATION_MS = 500f
    }

    override val shouldClip = false
    override val isAlwaysActive = true
    override val drawingOrder = 100f

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = geometry.bodySize,
        initialPivot = geometry.bodyPivot,
    )

    private var elapsedMilliseconds = 0f
    private var finished = false

    override fun update(deltaTimeInMilliseconds: Int) {
        if (finished) {
            return
        }

        elapsedMilliseconds += deltaTimeInMilliseconds
        if (elapsedMilliseconds >= HOLD_DURATION_MS) {
            finished = true
            worldMapScene.clearAttackSelectionHold(attackerCountryId, defenderCountryId)
            onFinished(this)
        }
    }

    override fun DrawScope.draw() = Unit
}
