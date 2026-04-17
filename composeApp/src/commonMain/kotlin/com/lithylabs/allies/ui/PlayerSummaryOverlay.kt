package com.lithylabs.allies.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.game.model.*

@Composable
internal fun PlayerSummaryOverlay(
    summaries: List<PlayerSummary>,
    currentPlayerId: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .padding(12.dp)
            .widthIn(min = 220.dp, max = 260.dp),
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
    gameState: GameState,
    currentState: GameState,
): List<PlayerSummary> = gameState.playerOrder.mapNotNull { playerId ->
    val player = gameState.players[playerId] ?: return@mapNotNull null
    val countries = currentState.map.values.filter { it.ownerId == playerId }
    PlayerSummary(
        player = player,
        countryCount = countries.size,
        troopCount = countries.sumOf { it.troopCount },
        cardCount = gameState.cardHands[playerId].orEmpty().size,
    )
}
