package com.lithylabs.allies

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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
