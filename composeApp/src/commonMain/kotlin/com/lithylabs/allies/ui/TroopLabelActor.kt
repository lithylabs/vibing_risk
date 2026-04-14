package com.lithylabs.allies.ui

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class TroopLabelActor(
    private val shape: CountryShape,
    geometry: WorldMapGeometry,
    private val textMeasurer: TextMeasurer,
    initialDisplayState: TroopLabelDisplayState,
) : Visible {
    companion object {
        private const val TROOP_BOX_HORIZONTAL_PADDING = 3f
        private const val TROOP_BOX_VERTICAL_PADDING = 1.5f
        private const val TROOP_BOX_CORNER_RADIUS = 2f
        private const val TROOP_SHADOW_OFFSET = 1.2f
        private const val TROOP_TEXT_SCENE_SIZE = 6f
    }

    override val shouldClip = false
    override val drawingOrder = -10f

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = geometry.bodySize,
        initialPivot = geometry.bodyPivot,
    )

    private var displayState = initialDisplayState

    fun update(displayState: TroopLabelDisplayState) {
        this.displayState = displayState
    }

    override fun DrawScope.draw() {
        val troopText = displayState.troopCount.toString()
        val textLayoutResult = textMeasurer.measure(
            text = AnnotatedString(troopText),
            style = troopTextStyle(),
        )
        val boxTopLeft = Offset(
            x = shape.center.x - textLayoutResult.size.width / 2f - TROOP_BOX_HORIZONTAL_PADDING,
            y = shape.center.y - textLayoutResult.size.height / 2f - TROOP_BOX_VERTICAL_PADDING,
        )
        val boxSize = Size(
            width = textLayoutResult.size.width + TROOP_BOX_HORIZONTAL_PADDING * 2f,
            height = textLayoutResult.size.height + TROOP_BOX_VERTICAL_PADDING * 2f,
        )
        val cornerRadius = CornerRadius(TROOP_BOX_CORNER_RADIUS, TROOP_BOX_CORNER_RADIUS)
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.35f),
            topLeft = boxTopLeft + Offset(TROOP_SHADOW_OFFSET, TROOP_SHADOW_OFFSET),
            size = boxSize,
            cornerRadius = cornerRadius,
        )
        drawRoundRect(
            color = displayState.ownerColor,
            topLeft = boxTopLeft,
            size = boxSize,
            cornerRadius = cornerRadius,
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.82f),
            topLeft = boxTopLeft,
            size = boxSize,
            cornerRadius = cornerRadius,
            style = Stroke(width = 0.6f),
        )
        drawText(
            textLayoutResult = textLayoutResult,
            topLeft = Offset(
                x = shape.center.x - textLayoutResult.size.width / 2f,
                y = shape.center.y - textLayoutResult.size.height / 2f,
            ),
        )
    }

    private fun DrawScope.troopTextStyle(): TextStyle = TextStyle(
        color = Color.White,
        fontSize = (TROOP_TEXT_SCENE_SIZE / density / fontScale).sp,
    )
}

data class TroopLabelDisplayState(
    val ownerColor: Color,
    val troopCount: Int,
)
