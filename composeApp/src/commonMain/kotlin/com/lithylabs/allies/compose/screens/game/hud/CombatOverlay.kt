package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import kotlin.math.*

@Composable
internal fun CombatContent(
    state: CombatOverlayState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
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

@Composable
private fun OddsContent(state: CombatOverlayState.Odds) {
    CombatStatRow(label = "Win", value = percentText(state.percentWin))
}

@Composable
private fun ResultContent(state: CombatOverlayState.Result) {
    CombatStatRow(
        label = "Outcome",
        value = if (state.attackerWon) "Won" else "Lost",
    )
    CombatStatRow(label = "Win", value = percentText(state.percentWin))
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
