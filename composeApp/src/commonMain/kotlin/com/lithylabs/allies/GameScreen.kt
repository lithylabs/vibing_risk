package com.lithylabs.allies

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.pandulapeter.kubriko.Kubriko
import com.pandulapeter.kubriko.KubrikoViewport
import com.pandulapeter.kubriko.helpers.extensions.sceneUnit
import com.pandulapeter.kubriko.manager.ActorManager
import com.pandulapeter.kubriko.manager.ViewportManager

@Composable
fun GameScreen(modifier: Modifier = Modifier) {
    val score by remember { mutableIntStateOf(0) }
    val kubriko = remember {
        Kubriko.newInstance(
            ViewportManager.newInstance(
                aspectRatioMode = ViewportManager.AspectRatioMode.Fixed(
                    ratio = GameViewportConfig.WIDTH / GameViewportConfig.HEIGHT,
                    width = GameViewportConfig.WIDTH.sceneUnit,
                ),
            ),
            ActorManager.newInstance(
                initialActors = listOf(CenteredBallActor()),
            )
        )
    }
    val viewportManager = remember(kubriko) { kubriko.get(ViewportManager::class) }
    DisposableEffect(kubriko) {
        onDispose { kubriko.dispose() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        KubrikoViewport(
            modifier = Modifier.fillMaxSize(),
            kubriko = kubriko,
        )
        ScoreOverlay(score = score)
        ZoomControls(
            onZoomIn = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_IN_FACTOR) },
            onZoomOut = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_OUT_FACTOR) },
        )
    }
}
