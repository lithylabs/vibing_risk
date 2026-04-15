package com.lithylabs.allies.ui

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class CountryActor(
    private val shape: CountryShape,
    geometry: WorldMapGeometry,
    initialDisplayState: CountryDisplayState,
) : Visible {
    companion object {
        private val DefaultBorderColor = Color(0xFF2F3338)
        private const val COUNTRY_STROKE_WIDTH = 0.6f
        private const val ACTIVE_COUNTRY_STROKE_WIDTH = COUNTRY_STROKE_WIDTH * 2f
    }

    override val shouldClip = false
    override val drawingOrder: Float
        get() = when {
            displayState.isSelected -> -2f
            displayState.isTargeted -> -1f
            displayState.isHighlighted -> 0f
            displayState.draftedTroops > 0 -> 0f
            else -> 1f
        }

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = geometry.bodySize,
        initialPivot = geometry.bodyPivot,
    )

    private val countryStroke = Stroke(width = COUNTRY_STROKE_WIDTH)
    private val activeCountryStroke = Stroke(width = ACTIVE_COUNTRY_STROKE_WIDTH)
    private var displayState = initialDisplayState

    fun update(displayState: CountryDisplayState) {
        this.displayState = displayState
    }

    override fun DrawScope.draw() {
        val fillColor = when {
            displayState.draftedTroops > 0 -> displayState.baseColor
            displayState.isSelected || displayState.isHighlighted || displayState.isTargeted -> displayState.highlightColor
            else -> displayState.baseColor
        }
        val borderColor = when {
            displayState.isTargeted -> displayState.targetBorderColor ?: displayState.darkColor
            displayState.isSelected || displayState.draftedTroops > 0 -> displayState.darkColor
            else -> DefaultBorderColor
        }
        val borderStroke = when {
            displayState.isSelected || displayState.isTargeted || displayState.draftedTroops > 0 -> activeCountryStroke
            else -> countryStroke
        }

        drawPath(
            path = shape.path,
            color = fillColor,
            style = Fill,
        )
        drawPath(
            path = shape.path,
            color = borderColor,
            style = borderStroke,
        )
    }
}
