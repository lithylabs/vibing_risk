package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import kotlin.math.*

@Composable
internal fun CombatOverlay(
    state: CombatOverlayState,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .padding(12.dp)
            .widthIn(min = 260.dp, max = 340.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = when (state) {
                    is CombatOverlayState.Odds -> "Combat odds"
                    is CombatOverlayState.Result -> "Combat result"
                },
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "${state.attackerCountryName} -> ${state.defenderCountryName}",
                style = MaterialTheme.typography.bodyMedium,
            )
            when (state) {
                is CombatOverlayState.Odds -> OddsContent(state)
                is CombatOverlayState.Result -> ResultContent(state)
            }
        }
    }
}

@Composable
private fun OddsContent(state: CombatOverlayState.Odds) {
    CombatStatRow(label = "Win", value = percentText(state.percentWin))
    CombatStatRow(
        label = "Attacker loss",
        value = rangeText(state.lowAttackerLoss, state.highAttackerLoss),
    )
    CombatStatRow(
        label = "Defender loss",
        value = rangeText(state.lowDefenderLoss, state.highDefenderLoss),
    )
}

@Composable
private fun ResultContent(state: CombatOverlayState.Result) {
    CombatStatRow(
        label = "Outcome",
        value = if (state.attackerWon) "Won" else "Lost",
    )
    CombatStatRow(label = "Win", value = percentText(state.percentWin))
    CombatStatRow(label = "Roll", value = rollText(state.winRoll, state.lossRoll))
    CombatStatRow(label = "Attacker loss", value = state.attackerLosses.toString())
    CombatStatRow(label = "Defender loss", value = state.defenderLosses.toString())
}

@Composable
private fun CombatStatRow(
    label: String,
    value: String,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private fun percentText(value: Double): String =
    "${value.roundToInt()}%"

private fun rollText(
    winRoll: Double,
    lossRoll: Double,
): String =
    "${percentText(winRoll)}/${percentText(lossRoll)}"

private fun rangeText(
    low: Double,
    high: Double,
): String = "${low.roundToInt()}-${high.roundToInt()}"
