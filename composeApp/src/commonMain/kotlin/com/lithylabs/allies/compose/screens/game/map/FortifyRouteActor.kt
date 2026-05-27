package com.lithylabs.allies.compose.screens.game.map

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class FortifyRouteActor(
    routeShapes: List<CountryShape>,
    geometry: WorldMapGeometry,
) : Visible, Dynamic {
    companion object {
        private const val DASH_LENGTH = 6f
        private const val GAP_LENGTH = 4f
        private const val DASH_SPEED_SCENE_UNITS_PER_MS = 0.035f
        private const val ROUTE_STROKE_WIDTH = 1.5f
    }

    override val shouldClip = false
    override val isAlwaysActive = true
    override val drawingOrder = -5f

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = geometry.bodySize,
        initialPivot = geometry.bodyPivot,
    )

    private val routePath = Path().apply {
        routeShapes.firstOrNull()?.center?.let { start ->
            moveTo(start.x, start.y)
            routeShapes.drop(1).forEach { shape ->
                lineTo(shape.center.x, shape.center.y)
            }
        }
    }
    private var elapsedMilliseconds = 0f

    override fun update(deltaTimeInMilliseconds: Int) {
        elapsedMilliseconds += deltaTimeInMilliseconds
    }

    override fun DrawScope.draw() {
        val interval = DASH_LENGTH + GAP_LENGTH
        val phase = -(elapsedMilliseconds * DASH_SPEED_SCENE_UNITS_PER_MS % interval)
        drawPath(
            path = routePath,
            color = Color.White.copy(alpha = 0.88f),
            style = Stroke(
                width = ROUTE_STROKE_WIDTH,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH_LENGTH, GAP_LENGTH), phase),
            ),
        )
    }
}
