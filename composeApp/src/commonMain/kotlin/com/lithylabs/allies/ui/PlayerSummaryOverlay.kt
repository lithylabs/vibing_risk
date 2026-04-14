package com.lithylabs.allies.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.game.*

internal data class PlayerSummary(
    val player: PlayerState,
    val countryCount: Int,
    val troopCount: Int,
    val cardCount: Int,
)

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

@Composable
private fun PlayerSummaryRow(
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
                .background(Color(summary.player.colorArgb), MaterialTheme.shapes.extraSmall),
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

internal fun playerSummaries(
    gameState: GameState,
    currentState: CurrentState,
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

private fun playerSummaryName(player: PlayerState): String {
    val controllerLabel = when (player.controller) {
        PlayerController.Human -> "Human"
        PlayerController.RandomAi -> "AI"
    }
    return "Player ${player.id + 1} $controllerLabel"
}
