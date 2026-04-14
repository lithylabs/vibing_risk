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
) : Visible, Dynamic {
    companion object {
        private const val SELECTED_COUNTRY_SCALE = 1.05f
        private const val SELECTION_ANIMATION_DURATION_MS = 500f
    }

    override val shouldClip = false
    override val isAlwaysActive = true
    override val drawingOrder: Float
        get() = when {
            displayState.isSelected -> -2f
            displayState.isTargeted -> -1f
            displayState.isHighlighted -> 0f
            else -> 1f
        }

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = geometry.bodySize,
        initialPivot = geometry.bodyPivot,
    )

    private val countryStroke = Stroke(width = 1f)
    private var displayState = initialDisplayState
    private var displayedScale = selectedScale(initialDisplayState.isSelected)
    private var scaleAnimationStart = displayedScale
    private var scaleAnimationTarget = displayedScale
    private var scaleAnimationElapsedMs = SELECTION_ANIMATION_DURATION_MS

    fun update(displayState: CountryDisplayState) {
        if (this.displayState.isSelected != displayState.isSelected) {
            scaleAnimationStart = displayedScale
            scaleAnimationTarget = selectedScale(displayState.isSelected)
            scaleAnimationElapsedMs = 0f
        }
        this.displayState = displayState
    }

    override fun update(deltaTimeInMilliseconds: Int) {
        if (scaleAnimationElapsedMs >= SELECTION_ANIMATION_DURATION_MS) {
            displayedScale = scaleAnimationTarget
            return
        }

        scaleAnimationElapsedMs = minOf(
            SELECTION_ANIMATION_DURATION_MS,
            scaleAnimationElapsedMs + deltaTimeInMilliseconds,
        )
        val progress = easeOutCubic(scaleAnimationElapsedMs / SELECTION_ANIMATION_DURATION_MS)
        displayedScale = lerpFloat(
            start = scaleAnimationStart,
            stop = scaleAnimationTarget,
            fraction = progress,
        )
    }

    override fun DrawScope.draw() {
        val ownerColor = displayState.ownerColor
        val fillColor = when {
            displayState.isHighlighted || displayState.isTargeted -> lighten(ownerColor)
            else -> ownerColor
        }

        withTransform({
            scale(
                scaleX = displayedScale,
                scaleY = displayedScale,
                pivot = shape.center,
            )
        }) {
            drawPath(
                path = shape.path,
                color = fillColor,
                style = Fill,
            )
            drawPath(
                path = shape.path,
                color = strokeColor(),
                style = countryStroke,
            )
        }
    }

    private fun strokeColor(): Color = if (displayState.isSelected || displayState.isTargeted) {
        displayState.ownerColor
    } else {
        Color(0xFF90A4AE)
    }

    private fun lighten(color: Color): Color = lerp(color, Color.White, 0.45f)

    private fun selectedScale(isSelected: Boolean): Float = if (isSelected) SELECTED_COUNTRY_SCALE else 1f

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

data class CountryDisplayState(
    val ownerColor: Color,
    val isSelected: Boolean,
    val isTargeted: Boolean,
    val isHighlighted: Boolean,
)
