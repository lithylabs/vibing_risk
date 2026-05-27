package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*

@Composable
fun BoxScope.ZoomControls(
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .align(Alignment.TopEnd)
            .padding(12.dp),
        tonalElevation = 4.dp,
    ) {
        Row {
            IconButton(onClick = onZoomOut) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = "Zoom out",
                )
            }
            IconButton(onClick = onZoomIn) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Zoom in",
                )
            }
        }
    }
}
