package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

@Composable
internal fun ActionLogOverlay(
    steps: List<GameViewStep>,
    displayedActionIndex: Int,
    latestActionIndex: Int,
    lastViewedActionIndex: Int,
    resetActionIndex: Int?,
    mapConfig: MapConfig,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onReplayLatest: () -> Unit,
    onSkipLatest: () -> Unit,
    onActionSelected: (Int) -> Unit,
) {
    val firstActionIndex = steps.firstOrNull()?.action?.actionIndex ?: 0
    val viewedStepCount = remember(lastViewedActionIndex, resetActionIndex) {
        steps.indexOfLast { step -> step.action.actionIndex <= lastViewedActionIndex } + 1
    }
    if (viewedStepCount == 0) {
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(lastViewedActionIndex) {
        listState.scrollToItem(0)
    }

    Surface(
        modifier = modifier
            .widthIn(min = 260.dp, max = 300.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Action log",
                    style = MaterialTheme.typography.titleSmall,
                )
                Row {
                    IconButton(
                        onClick = onBack,
                        enabled = displayedActionIndex > firstActionIndex,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back one action",
                        )
                    }
                    IconButton(
                        onClick = onReplayLatest,
                        enabled = displayedActionIndex < latestActionIndex,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Replay to latest",
                        )
                    }
                    IconButton(
                        onClick = onSkipLatest,
                        enabled = displayedActionIndex < latestActionIndex,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Skip to latest",
                        )
                    }
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(
                    count = viewedStepCount,
                    key = { rowIndex ->
                        steps[viewedStepCount - 1 - rowIndex].action.actionIndex
                    },
                ) { rowIndex ->
                    val action = steps[viewedStepCount - 1 - rowIndex].action
                    val isDisplayed = action.actionIndex == displayedActionIndex
                    Text(
                        text = describeAction(
                            playerLabel = playerLabel(action.playerId),
                            action = action,
                            mapConfig = mapConfig,
                        ),
                        style = if (isDisplayed) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = if (isDisplayed) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onActionSelected(action.actionIndex) },
                    )
                }
            }
        }
    }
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
                "$playerLabel eliminated ${playerLabel(killedPlayerId)} at ${countryName(action.defenderCountry)}"
            }
            action.resumedDraft ->
                "$playerLabel conquered ${countryName(action.defenderCountry)} and resumed draft"
            action.conquered ->
                "$playerLabel conquered ${countryName(action.defenderCountry)} from ${countryName(action.attackerCountry)}"
            else ->
                "$playerLabel attacked ${countryName(action.defenderCountry)} from ${countryName(action.attackerCountry)}"
        }
        is GameAction.AdjustAttackMove -> "$playerLabel moved ${action.movedTroops} troops"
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

private fun playerLabel(playerId: String): String = "Player $playerId"
