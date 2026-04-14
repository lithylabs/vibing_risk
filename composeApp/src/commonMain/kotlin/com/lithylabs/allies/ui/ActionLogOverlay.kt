package com.lithylabs.allies.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.game.*

@Composable
internal fun ActionLogOverlay(
    actions: List<String>,
    modifier: Modifier = Modifier,
) {
    if (actions.isEmpty()) {
        return
    }

    Surface(
        modifier = modifier
            .padding(12.dp)
            .widthIn(min = 260.dp, max = 420.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Action log",
                style = MaterialTheme.typography.titleSmall,
            )
            actions.forEach { action ->
                Text(
                    text = action,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

internal fun recentActionDescriptions(
    gameState: GameState,
    mapConfig: MapConfig,
    limit: Int = 6,
): List<String> = gameState.turns
    .flatMap { turn ->
        turn.actions.map { action ->
            describeAction(
                playerLabel = "Player ${turn.playerId + 1}",
                action = action,
                mapConfig = mapConfig,
            )
        }
    }
    .takeLast(limit)

private fun describeAction(
    playerLabel: String,
    action: GameAction,
    mapConfig: MapConfig,
): String {
    fun countryName(countryId: String): String =
        mapConfig.countries.firstOrNull { it.id == countryId }?.name ?: countryId.replace('_', ' ')

    return when (action) {
        is GameAction.PlaceTroops -> "$playerLabel placed ${action.numberTroops} on ${countryName(action.country)}"
        is GameAction.TargetCountry -> "$playerLabel targeted ${countryName(action.targetCountry)}"
        is GameAction.AttackCountry -> if (action.conquered) {
            "$playerLabel conquered ${countryName(action.defenderCountry)} from ${countryName(action.attackerCountry)}"
        } else {
            "$playerLabel attacked ${countryName(action.defenderCountry)} from ${countryName(action.attackerCountry)}"
        }
        is GameAction.FortifyCountry -> "$playerLabel fortified ${countryName(action.targetCountry)}"
        is GameAction.TradeCards -> "$playerLabel traded cards for ${action.troopBonus} troops"
        is GameAction.EndDraft -> "$playerLabel ended draft"
        is GameAction.EndAttack -> "$playerLabel ended attack"
        is GameAction.EndTurn -> "$playerLabel ended turn"
    }
}
