package com.lithylabs.allies.compose.screens.game.map

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class CountryActor(
    private val shape: CountryShape,
    geometry: WorldMapGeometry,
    initialDisplayState: CountryDisplayState,
) : Visible, Dynamic {
    companion object {
        private val DefaultBorderColor = Color(0xFF2F3338)
        private const val COUNTRY_STROKE_WIDTH = 0.6f
        private const val ACTIVE_COUNTRY_STROKE_WIDTH = COUNTRY_STROKE_WIDTH * 2f
        private const val COLOR_ANIMATION_DURATION_MS = 500f
    }

    override val shouldClip = false
    override val isAlwaysActive = true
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
    private var displayedBaseColor = initialDisplayState.baseColor
    private var displayedHighlightColor = initialDisplayState.highlightColor
    private var displayedDarkColor = initialDisplayState.darkColor
    private var baseColorAnimationStart = displayedBaseColor
    private var highlightColorAnimationStart = displayedHighlightColor
    private var darkColorAnimationStart = displayedDarkColor
    private var colorAnimationElapsedMs = COLOR_ANIMATION_DURATION_MS

    fun update(displayState: CountryDisplayState) {
        if (
            this.displayState.baseColor != displayState.baseColor ||
            this.displayState.highlightColor != displayState.highlightColor ||
            this.displayState.darkColor != displayState.darkColor
        ) {
            baseColorAnimationStart = displayedBaseColor
            highlightColorAnimationStart = displayedHighlightColor
            darkColorAnimationStart = displayedDarkColor
            colorAnimationElapsedMs = 0f
        }
        this.displayState = displayState
    }

    override fun update(deltaTimeInMilliseconds: Int) {
        if (colorAnimationElapsedMs >= COLOR_ANIMATION_DURATION_MS) {
            displayedBaseColor = displayState.baseColor
            displayedHighlightColor = displayState.highlightColor
            displayedDarkColor = displayState.darkColor
            return
        }

        colorAnimationElapsedMs = minOf(
            COLOR_ANIMATION_DURATION_MS,
            colorAnimationElapsedMs + deltaTimeInMilliseconds,
        )
        val progress = colorAnimationElapsedMs / COLOR_ANIMATION_DURATION_MS
        displayedBaseColor = lerp(baseColorAnimationStart, displayState.baseColor, progress)
        displayedHighlightColor = lerp(highlightColorAnimationStart, displayState.highlightColor, progress)
        displayedDarkColor = lerp(darkColorAnimationStart, displayState.darkColor, progress)
    }

    override fun DrawScope.draw() {
        val fillColor = when {
            displayState.isSelected || displayState.isHighlighted || displayState.isTargeted -> displayedHighlightColor
            displayState.draftedTroops > 0 -> displayedBaseColor
            else -> displayedBaseColor
        }
        val borderColor = when {
            displayState.isTargeted -> displayState.targetBorderColor ?: displayState.darkColor
            displayState.isSelected || displayState.draftedTroops > 0 -> displayedDarkColor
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
