package com.lithylabs.allies.ui

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class PlayerStartActor(
    geometry: WorldMapGeometry,
    private val worldWidth: Float,
    private val worldHeight: Float,
    private val playerLabel: String,
    private val playerColor: Color,
    private val textColor: Color,
    private val textMeasurer: TextMeasurer,
    private val onFinished: (PlayerStartActor) -> Unit,
) : Visible, Dynamic {
    companion object {
        private const val ANIMATION_DURATION_MS = 1_300f
        private const val FADE_IN_PORTION = 0.2f
        private const val FADE_OUT_PORTION = 0.25f
        private const val TEXT_SCENE_SIZE = 14f
        private const val SUBTEXT_SCENE_SIZE = 7f
        private const val SHADOW_OFFSET = 1.5f
        private const val PADDING_HORIZONTAL = 10f
        private const val PADDING_VERTICAL = 7f
        private const val CORNER_RADIUS = 5f
        private const val FLOAT_DISTANCE = 10f
    }

    override val shouldClip = false
    override val isAlwaysActive = true
    override val drawingOrder = -30f

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = geometry.bodySize,
        initialPivot = geometry.bodyPivot,
    )

    private var elapsedMilliseconds = 0f
    private var finished = false

    override fun update(deltaTimeInMilliseconds: Int) {
        if (finished) return

        elapsedMilliseconds += deltaTimeInMilliseconds
        if (elapsedMilliseconds >= ANIMATION_DURATION_MS) {
            finished = true
            onFinished(this)
        }
    }

    override fun DrawScope.draw() {
        val progress = (elapsedMilliseconds / ANIMATION_DURATION_MS).coerceIn(0f, 1f)
        val alpha = overlayAlpha(progress)
        val yOffset = -FLOAT_DISTANCE * easeOutCubic(progress)

        val titleLayout = textMeasurer.measure(
            text = AnnotatedString(playerLabel),
            style = textStyle(TEXT_SCENE_SIZE, textColor.copy(alpha = alpha)),
        )
        val subtitleLayout = textMeasurer.measure(
            text = AnnotatedString("Turn start"),
            style = textStyle(SUBTEXT_SCENE_SIZE, textColor.copy(alpha = alpha * 0.92f)),
        )

        val contentWidth = maxOf(titleLayout.size.width, subtitleLayout.size.width).toFloat()
        val contentHeight = titleLayout.size.height + subtitleLayout.size.height + 3f
        val boxSize = Size(
            width = contentWidth + PADDING_HORIZONTAL * 2f,
            height = contentHeight + PADDING_VERTICAL * 2f,
        )
        val center = Offset(worldWidth / 2f, worldHeight * 0.18f + yOffset)
        val boxTopLeft = Offset(
            x = center.x - boxSize.width / 2f,
            y = center.y - boxSize.height / 2f,
        )

        drawRoundRect(
            color = Color.Black.copy(alpha = alpha * 0.24f),
            topLeft = boxTopLeft + Offset(SHADOW_OFFSET, SHADOW_OFFSET),
            size = boxSize,
            cornerRadius = CornerRadius(CORNER_RADIUS, CORNER_RADIUS),
        )
        drawRoundRect(
            color = playerColor.copy(alpha = alpha * 0.88f),
            topLeft = boxTopLeft,
            size = boxSize,
            cornerRadius = CornerRadius(CORNER_RADIUS, CORNER_RADIUS),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = alpha * 0.72f),
            topLeft = boxTopLeft,
            size = boxSize,
            cornerRadius = CornerRadius(CORNER_RADIUS, CORNER_RADIUS),
            style = Stroke(width = 0.8f),
        )

        val titleTopLeft = Offset(
            x = center.x - titleLayout.size.width / 2f,
            y = boxTopLeft.y + PADDING_VERTICAL,
        )
        drawText(
            textLayoutResult = titleLayout,
            topLeft = titleTopLeft,
        )

        val subtitleTopLeft = Offset(
            x = center.x - subtitleLayout.size.width / 2f,
            y = titleTopLeft.y + titleLayout.size.height + 3f,
        )
        drawText(
            textLayoutResult = subtitleLayout,
            topLeft = subtitleTopLeft,
        )
    }

    private fun overlayAlpha(progress: Float): Float =
        when {
            progress <= FADE_IN_PORTION -> progress / FADE_IN_PORTION
            progress >= 1f - FADE_OUT_PORTION -> (1f - progress) / FADE_OUT_PORTION
            else -> 1f
        }.coerceIn(0f, 1f)

    private fun easeOutCubic(progress: Float): Float {
        val remaining = 1f - progress.coerceIn(0f, 1f)
        return 1f - remaining * remaining * remaining
    }

    private fun DrawScope.textStyle(
        sceneFontSize: Float,
        color: Color,
    ): TextStyle = TextStyle(
        color = color,
        fontSize = (sceneFontSize / density / fontScale).sp,
    )
}
