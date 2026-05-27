package com.lithylabs.allies.compose.screens.game.map

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*
import kotlin.math.*

class TargetCountryArrowActor(
    private val sourceShape: CountryShape,
    private val targetShape: CountryShape,
    geometry: WorldMapGeometry,
) : Visible, Dynamic {
    companion object {
        private const val ARROW_SPAWN_INTERVAL_MS = 200f
        private const val ARROW_SPEED_SCENE_UNITS_PER_MS = 0.05f
        private const val ARROW_HEAD_LENGTH = 4.5f
        private const val ARROW_HEAD_ANGLE_DEGREES = 32f
        private const val ARROW_STROKE_WIDTH = 1.2f
    }

    override val shouldClip = false
    override val isAlwaysActive = true
    override val drawingOrder = -5f

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = geometry.bodySize,
        initialPivot = geometry.bodyPivot,
    )

    private var elapsedMilliseconds = 0f

    override fun update(deltaTimeInMilliseconds: Int) {
        elapsedMilliseconds += deltaTimeInMilliseconds
    }

    override fun DrawScope.draw() {
        val source = sourceShape.center
        val target = targetShape.center
        val vector = target - source
        val distance = vector.getDistance()
        if (distance <= 0f) {
            return
        }

        val travelDurationMilliseconds = distance / ARROW_SPEED_SCENE_UNITS_PER_MS
        val firstActiveArrowIndex = max(
            0,
            floor((elapsedMilliseconds - travelDurationMilliseconds) / ARROW_SPAWN_INTERVAL_MS).toInt(),
        )
        val lastReleasedArrowIndex = floor(elapsedMilliseconds / ARROW_SPAWN_INTERVAL_MS).toInt() - 1
        if (lastReleasedArrowIndex < firstActiveArrowIndex) {
            return
        }

        val angleDegrees = atan2(vector.y, vector.x) * 180f / PI.toFloat()
        for (index in firstActiveArrowIndex..lastReleasedArrowIndex) {
            val spawnTime = (index + 1) * ARROW_SPAWN_INTERVAL_MS
            val age = elapsedMilliseconds - spawnTime
            if (age < 0f || age > travelDurationMilliseconds) {
                continue
            }

            val travelProgress = (age / travelDurationMilliseconds)
                .coerceIn(0f, 1f)
            val tip = Offset(
                x = source.x + vector.x * travelProgress,
                y = source.y + vector.y * travelProgress,
            )
            val fadeInAlpha = (age / ARROW_SPAWN_INTERVAL_MS).coerceIn(0f, 1f)
            val targetFade = if (travelProgress > 0.82f) {
                ((1f - travelProgress) / 0.18f).coerceIn(0f, 1f)
            } else {
                1f
            }
            drawArrow(
                tip = tip,
                angleDegrees = angleDegrees,
                alpha = fadeInAlpha * targetFade,
            )
        }
    }

    private fun DrawScope.drawArrow(
        tip: Offset,
        angleDegrees: Float,
        alpha: Float,
    ) {
        val color = Color.White.copy(alpha = alpha.coerceIn(0f, 1f))
        drawArrowHeadArm(
            color = color,
            tip = tip,
            angleRadians = (angleDegrees + 180f - ARROW_HEAD_ANGLE_DEGREES).toRadians(),
        )
        drawArrowHeadArm(
            color = color,
            tip = tip,
            angleRadians = (angleDegrees + 180f + ARROW_HEAD_ANGLE_DEGREES).toRadians(),
        )
    }

    private fun DrawScope.drawArrowHeadArm(
        color: Color,
        tip: Offset,
        angleRadians: Float,
    ) {
        drawLine(
            color = color,
            start = tip,
            end = tip + Offset(
                x = cos(angleRadians) * ARROW_HEAD_LENGTH,
                y = sin(angleRadians) * ARROW_HEAD_LENGTH,
            ),
            strokeWidth = ARROW_STROKE_WIDTH,
            cap = StrokeCap.Round,
        )
    }

    private fun Float.toRadians(): Float = this * PI.toFloat() / 180f
}
