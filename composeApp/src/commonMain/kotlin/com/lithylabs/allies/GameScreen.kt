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
import com.pandulapeter.kubriko.manager.ActorManager

@Composable
fun GameScreen(modifier: Modifier = Modifier) {
    val score by remember { mutableIntStateOf(0) }
    val kubriko = remember {
        Kubriko.newInstance(
            ActorManager.newInstance(
                initialActors = listOf(CenteredBallActor()),
            )
        )
    }
    DisposableEffect(kubriko) {
        onDispose { kubriko.dispose() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        KubrikoViewport(
            modifier = Modifier.fillMaxSize(),
            kubriko = kubriko,
        )
        ScoreOverlay(score = score)
    }
}
