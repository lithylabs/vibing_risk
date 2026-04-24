package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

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
    actions: List<GameAction>,
    mapConfig: MapConfig,
    limit: Int = 6,
): List<String> {
    var currentPlayerId = actions.firstOrNull()?.playerId ?: 0
    return actions.map { action ->
        if (action is GameAction.StartGame) {
            currentPlayerId = action.playerId
        }
        describeAction(
            playerLabel = "Player ${currentPlayerId + 1}",
            action = action,
            mapConfig = mapConfig,
        )
    }
    .takeLast(limit)
}

private fun describeAction(
    playerLabel: String,
    action: GameAction,
    mapConfig: MapConfig,
): String {
    fun countryName(countryId: String): String =
        mapConfig.countries.firstOrNull { it.id == countryId }?.name ?: countryId.replace('_', ' ')

    return when (action) {
        is GameAction.StartGame -> "Game started"
        is GameAction.AdjustDraftTroops -> "$playerLabel adjusted ${action.numberTroops} on ${countryName(action.country)}"
        is GameAction.TargetCountry -> "$playerLabel targeted ${countryName(action.targetCountry)}"
        is GameAction.AttackCountry -> when {
            action.killedPlayerId != null -> {
                val killedPlayerId = action.killedPlayerId ?: error("Missing killedPlayerId")
                "$playerLabel eliminated Player ${killedPlayerId + 1} at ${countryName(action.defenderCountry)}"
            }
            action.resumedDraft ->
                "$playerLabel conquered ${countryName(action.defenderCountry)} and resumed draft"
            action.conquered ->
                "$playerLabel conquered ${countryName(action.defenderCountry)} from ${countryName(action.attackerCountry)}"
            else ->
                "$playerLabel attacked ${countryName(action.defenderCountry)} from ${countryName(action.attackerCountry)}"
        }
        is GameAction.MoveConqueredTroops -> "$playerLabel moved ${action.movedTroops} troops"
        is GameAction.TargetFortifyCountry -> "$playerLabel targeted fortify to ${countryName(action.targetCountry)}"
        is GameAction.CancelFortify -> "$playerLabel canceled fortify"
        is GameAction.FortifyCountry -> "$playerLabel fortified ${countryName(action.targetCountry)}"
        is GameAction.TradeCards -> "$playerLabel traded cards for ${action.troopBonus} troops"
        is GameAction.EndDraft -> "$playerLabel ended draft"
        is GameAction.EndAttack -> "$playerLabel ended attack"
        is GameAction.EndTurn -> if (action.awardedCardId != null) {
            "$playerLabel ended turn and drew a card"
        } else {
            "$playerLabel ended turn"
        }
    }
}
