package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*

@Composable
fun BoxScope.GameInfoOverlay(
    gameId: String,
    playerId: String,
    latestActionIndex: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .align(Alignment.TopStart)
            .padding(12.dp)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        InfoText("Game: $gameId")
        InfoText("Player: $playerId")
        InfoText("Action: $latestActionIndex")
    }
}

@Composable
private fun InfoText(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodySmall,
    )
}
