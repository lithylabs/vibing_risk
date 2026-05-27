package com.lithylabs.allies.compose.screens.game.map

object GameViewportConfig {
    const val ZOOM_IN_FACTOR = 1.2f
    const val ZOOM_OUT_FACTOR = 1f / ZOOM_IN_FACTOR
    const val MINIMUM_SCALE_FACTOR = 0.05f
    const val MAXIMUM_SCALE_FACTOR = 40f
    const val INITIAL_FIT_SCALE_FACTOR = 0.88f
    const val MINIMUM_USER_SCALE_FACTOR = 0.75f
    const val INITIAL_CAMERA_X_OFFSET_FRACTION = 0.06f
}
