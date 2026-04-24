package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*

internal sealed interface GameOutcomeOverlayState {
    val playerLabel: String
    val isDismissible: Boolean

    data class PlayerDefeated(
        override val playerLabel: String,
    ) : GameOutcomeOverlayState {
        override val isDismissible = false
    }

    data class Defeat(
        override val playerLabel: String,
    ) : GameOutcomeOverlayState {
        override val isDismissible = true
    }

    data class Victory(
        override val playerLabel: String,
    ) : GameOutcomeOverlayState {
        override val isDismissible = true
    }
}

@Composable
internal fun GameOutcomeOverlay(
    state: GameOutcomeOverlayState,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
) {
    val title = when (state) {
        is GameOutcomeOverlayState.PlayerDefeated -> "${state.playerLabel} defeated"
        is GameOutcomeOverlayState.Defeat -> "Defeat"
        is GameOutcomeOverlayState.Victory -> "Victory"
    }
    val message = when (state) {
        is GameOutcomeOverlayState.PlayerDefeated -> "${state.playerLabel} has fallen"
        is GameOutcomeOverlayState.Defeat -> "${state.playerLabel} has no countries remaining"
        is GameOutcomeOverlayState.Victory -> "${state.playerLabel} controls the world"
    }
    val containerColor = when (state) {
        is GameOutcomeOverlayState.Defeat -> MaterialTheme.colorScheme.errorContainer
        is GameOutcomeOverlayState.PlayerDefeated,
        is GameOutcomeOverlayState.Victory -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when (state) {
        is GameOutcomeOverlayState.Defeat -> MaterialTheme.colorScheme.onErrorContainer
        is GameOutcomeOverlayState.PlayerDefeated,
        is GameOutcomeOverlayState.Victory -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        modifier = modifier
            .padding(24.dp)
            .widthIn(min = 320.dp, max = 620.dp)
            .then(
                if (state.isDismissible) {
                    Modifier.clickable(onClick = onDismiss)
                } else {
                    Modifier
                }
            ),
        color = containerColor.copy(alpha = 0.96f),
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 36.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.isDismissible) {
                Text(
                    text = "Click to dismiss",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
