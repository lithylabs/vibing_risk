package com.lithylabs.allies.compose.screens.game.map

import androidx.compose.ui.geometry.*
import androidx.compose.ui.input.pointer.*
import com.pandulapeter.kubriko.*
import com.pandulapeter.kubriko.manager.*
import com.pandulapeter.kubriko.pointerInput.*
import com.pandulapeter.kubriko.types.*
import kotlin.math.*
import kotlin.time.*
import kotlin.time.Duration.Companion.milliseconds

class GameInputActor(
    private val worldMapScene: WorldMapScene,
    private val mapController: MapController,
    private val isInputEnabled: () -> Boolean,
    private val minimumScaleFactor: () -> Float,
) : PointerInputAware {
    private lateinit var viewportManager: ViewportManager
    private var primaryPointerId: PointerId? = null
    private var activePointerCount: Int = 0
    private var dragDistance: Float = 0f
    private var lastTapOffset: Offset? = null
    private var lastTapTime: TimeMark? = null

    override fun onAdded(kubriko: Kubriko) {
        viewportManager = kubriko.get(ViewportManager::class)
    }

    override fun handleActivePointers(pointers: kotlinx.collections.immutable.PersistentMap<PointerId, Offset>) {
        activePointerCount = pointers.size
    }

    override fun onPointerPressed(pointerId: PointerId, screenOffset: Offset) {
        if (primaryPointerId == null) {
            primaryPointerId = pointerId
            dragDistance = 0f
        }
    }

    override fun onPointerReleased(pointerId: PointerId, screenOffset: Offset) {
        if (pointerId != primaryPointerId) {
            return
        }
        val shouldHandleTap = dragDistance <= TAP_SLOP_PX && activePointerCount <= 1
        primaryPointerId = null
        dragDistance = 0f
        if (shouldHandleTap) {
            handleTap(screenOffset)
        }
    }

    override fun onPointerDrag(screenOffset: Offset) {
        if (activePointerCount > 1) {
            return
        }
        dragDistance += screenOffset.getDistance()
        viewportManager.addToCameraPosition(
            Offset(
                x = -screenOffset.x,
                y = -screenOffset.y,
            )
        )
    }

    override fun onPointerZoom(position: Offset, factor: Float) {
        val sceneOffsetBeforeZoom = sceneOffset(position)
        val currentScaleFactor = viewportManager.scaleFactor.value.horizontal
        viewportManager.setScaleFactor(max(currentScaleFactor * factor, minimumScaleFactor()))
        val viewportSize = viewportManager.size.value
        val scaleFactor = viewportManager.scaleFactor.value
        val cursorOffsetFromCenter = Offset(
            x = position.x - viewportSize.width / 2f,
            y = position.y - viewportSize.height / 2f,
        )
        viewportManager.setCameraPosition(
            sceneOffsetBeforeZoom - SceneOffset(cursorOffsetFromCenter) / scaleFactor
        )
    }

    private fun handleTap(screenOffset: Offset) {
        val sceneOffset = sceneOffset(screenOffset)
        val countryId = worldMapScene.countryIdAt(sceneOffset)
        if (!isInputEnabled()) {
            return
        }
        val isDoubleTap = lastTapOffset?.let { previousOffset ->
            lastTapTime?.elapsedNow()?.let { elapsed ->
                elapsed <= DOUBLE_TAP_TIMEOUT && (previousOffset - screenOffset).getDistance() <= DOUBLE_TAP_SLOP_PX
            }
        } == true
        lastTapOffset = screenOffset
        lastTapTime = TimeSource.Monotonic.markNow()
        if (countryId == null) {
            mapController.clickEmptyMap()
            return
        }
        mapController.clickCountry(countryId, isDoubleTap)
    }

    private fun sceneOffset(screenOffset: Offset): SceneOffset {
        val scaleFactor = viewportManager.scaleFactor.value
        val viewportTopLeft = viewportManager.topLeft.value
        return viewportTopLeft + SceneOffset(
            Offset(
                x = screenOffset.x / scaleFactor.horizontal,
                y = screenOffset.y / scaleFactor.vertical,
            )
        )
    }

    private companion object {
        const val TAP_SLOP_PX = 12f
        const val DOUBLE_TAP_SLOP_PX = 24f
        val DOUBLE_TAP_TIMEOUT = 300.milliseconds
    }
}
