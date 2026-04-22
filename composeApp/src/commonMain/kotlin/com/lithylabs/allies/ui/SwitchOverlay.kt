package com.lithylabs.allies.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.*

@Composable
fun SwitchOverlay(
    switchOverlayState: SwitchOverlayState,
    modifier: Modifier = Modifier,
    onReady: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(Color(0xB3000000))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(min = 280.dp, max = 420.dp),
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 8.dp,
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (switchOverlayState) {
                    is SwitchOverlayState.Mismatch -> {
                        Text(
                            text = "State corrected",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = switchOverlayState.message,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Button(onClick = onReady) {
                            Text("Okay")
                        }
                    }

                    is SwitchOverlayState.PlayerPlaying -> {
                        Text(
                            text = "Player ${switchOverlayState.playerId + 1}",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = "is Playing",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }

                    is SwitchOverlayState.Ready -> {
                        Text(
                            text = "Player ${switchOverlayState.playerId + 1}",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = "Ready",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Button(onClick = onReady) {
                            Text("Start")
                        }
                    }
                }
            }
        }
    }
}
