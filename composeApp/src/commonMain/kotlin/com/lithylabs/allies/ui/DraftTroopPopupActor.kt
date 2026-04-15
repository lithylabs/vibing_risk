package com.lithylabs.allies.ui

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class DraftTroopPopupActor(
    private val shape: CountryShape,
    geometry: WorldMapGeometry,
    private val delta: Int,
    private val textMeasurer: TextMeasurer,
    private val onFinished: (DraftTroopPopupActor) -> Unit,
) : Visible, Dynamic {
    companion object {
        private const val ANIMATION_DURATION_MS = 1_000f
        private const val TEXT_SCENE_SIZE = 10f
        private const val SHADOW_OFFSET = 1.2f
        private const val START_SCALE = 0.8f
        private const val END_SCALE = 1.6f
        private const val FLOAT_DISTANCE = 12f
    }

    override val shouldClip = false
    override val isAlwaysActive = true
    override val drawingOrder = -20f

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
        if (elapsedMilliseconds >= ANIMATION_DURATION_MS) {
            finished = true
            onFinished(this)
        }
    }

    override fun DrawScope.draw() {
        val progress = (elapsedMilliseconds / ANIMATION_DURATION_MS).coerceIn(0f, 1f)
        val easedProgress = easeOutCubic(progress)
        val alpha = 1f - progress
        val scale = lerpFloat(START_SCALE, END_SCALE, easedProgress)
        val textLayoutResult = textMeasurer.measure(
            text = AnnotatedString(deltaText()),
            style = popupTextStyle(alpha),
        )
        val center = shape.center + Offset(
            x = 0f,
            y = -FLOAT_DISTANCE * easedProgress,
        )
        val topLeft = Offset(
            x = center.x - textLayoutResult.size.width / 2f,
            y = center.y - textLayoutResult.size.height / 2f,
        )

        withTransform({
            scale(
                scaleX = scale,
                scaleY = scale,
                pivot = center,
            )
        }) {
            drawText(
                textLayoutResult = textMeasurer.measure(
                    text = AnnotatedString(deltaText()),
                    style = popupTextStyle(alpha * 0.45f, Color.Black),
                ),
                topLeft = topLeft + Offset(SHADOW_OFFSET, SHADOW_OFFSET),
            )
            drawText(
                textLayoutResult = textLayoutResult,
                topLeft = topLeft,
            )
        }
    }

    private fun deltaText(): String = if (delta > 0) "+$delta" else delta.toString()

    private fun DrawScope.popupTextStyle(
        alpha: Float,
        color: Color = Color.White,
    ): TextStyle = TextStyle(
        color = color.copy(alpha = alpha.coerceIn(0f, 1f)),
        fontSize = (TEXT_SCENE_SIZE / density / fontScale).sp,
    )

    private fun lerpFloat(
        start: Float,
        stop: Float,
        fraction: Float,
    ): Float = start + (stop - start) * fraction

    private fun easeOutCubic(progress: Float): Float {
        val remaining = 1f - progress.coerceIn(0f, 1f)
        return 1f - remaining * remaining * remaining
    }
}
