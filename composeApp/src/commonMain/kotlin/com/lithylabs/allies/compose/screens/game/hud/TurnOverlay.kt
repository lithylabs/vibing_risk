package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

@Composable
internal fun TurnOverlay(
    currentState: GameView,
    playerColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(12.dp),
        color = playerColor.copy(alpha = 0.94f),
        contentColor = textColor,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .background(textColor.copy(alpha = 0.86f), MaterialTheme.shapes.extraSmall),
            )
            Text(
                text = currentState.playerById.getValue(currentState.playerId).name,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = currentState.phase.name,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (currentState.phase == TurnPhase.Draft) {
                Text(
                    text = "Resources ${currentState.resources}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
