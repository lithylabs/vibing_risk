package com.lithylabs.allies

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.pandulapeter.kubriko.actor.body.BoxBody
import com.pandulapeter.kubriko.actor.traits.Visible
import com.pandulapeter.kubriko.helpers.extensions.sceneUnit
import com.pandulapeter.kubriko.types.SceneOffset
import com.pandulapeter.kubriko.types.SceneSize

class CenteredBallActor : Visible {
    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = SceneSize(80f.sceneUnit, 80f.sceneUnit),
        initialPivot = SceneOffset(40f.sceneUnit, 40f.sceneUnit),
    )

    override fun DrawScope.draw() {
        drawCircle(
            color = Color(0xFF2E7D32),
            radius = 40f,
            center = body.pivot.raw,
        )
    }
}
