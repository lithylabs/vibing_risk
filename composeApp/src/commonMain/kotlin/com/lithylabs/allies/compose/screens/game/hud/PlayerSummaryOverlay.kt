package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

@Composable
internal fun PlayerSummaryOverlay(
    summaries: List<PlayerSummary>,
    currentPlayerId: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .padding(12.dp)
            .widthIn(min = 260.dp, max = 300.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Players",
                style = MaterialTheme.typography.titleSmall,
            )
            summaries.forEach { summary ->
                PlayerSummaryRow(
                    summary = summary,
                    isCurrentPlayer = summary.player.id == currentPlayerId,
                )
            }
        }
    }
}

internal fun playerSummaries(
    gameView: GameView,
    currentState: GameView,
): List<PlayerSummary> = gameView.players.map { player ->
    val playerId = player.id
    val countries = currentState.map.values.filter { it.ownerId == playerId }
    PlayerSummary(
        player = player,
        countryCount = countries.size,
        troopCount = countries.sumOf { it.troopCount },
        cardCount = player.cardCount,
    )
}
