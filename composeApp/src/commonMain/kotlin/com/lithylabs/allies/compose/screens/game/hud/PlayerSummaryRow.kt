package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

@Composable
internal fun PlayerSummaryRow(
    summary: PlayerSummary,
    isCurrentPlayer: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = if (isCurrentPlayer) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                },
                shape = MaterialTheme.shapes.extraSmall,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .background(
                    Color(PlayerColorPalettes.colorsFor(summary.player).baseArgb),
                    MaterialTheme.shapes.extraSmall,
                ),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = playerSummaryName(summary.player),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "${summary.troopCount} troops",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "${summary.countryCount} countries",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "${summary.cardCount} cards",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun playerSummaryName(player: PlayerView): String {
    val controllerLabel = when (player.playerType) {
        PlayerType.Human -> "Human"
        PlayerType.AI -> "AI"
    }
    return "Player ${player.id + 1} $controllerLabel"
}
