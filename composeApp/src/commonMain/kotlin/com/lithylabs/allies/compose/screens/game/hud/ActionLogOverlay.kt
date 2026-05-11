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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

@Composable
internal fun ActionLogOverlay(
    steps: List<GameViewStep>,
    sessionPlayerId: String,
    currentPlayerId: String,
    playerById: Map<String, PlayerView>,
    displayedActionIndex: Int,
    latestActionIndex: Int,
    lastViewedActionIndex: Int,
    viewsChangedVersion: Int,
    mapConfig: MapConfig,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onReplayLatest: () -> Unit,
    onSkipLatest: () -> Unit,
    onActionSelected: (Int) -> Unit,
) {
    val firstActionIndex = steps.firstOrNull()?.action?.actionIndex ?: 0
    val viewedStepCount = remember(lastViewedActionIndex, viewsChangedVersion) {
        steps.indexOfLast { step -> step.action.actionIndex <= lastViewedActionIndex } + 1
    }
    val visibleStepIndices = remember(steps, viewedStepCount, viewsChangedVersion) {
        (0 until viewedStepCount)
            .filter { index -> !steps[index].action.isHiddenInActionLog() }
    }
    if (visibleStepIndices.isEmpty()) {
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(lastViewedActionIndex) {
        listState.scrollToItem(0)
    }

    Surface(
        modifier = modifier
            .widthIn(min = 260.dp, max = 300.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = playerBaseColor(
                            playerId = currentPlayerId,
                            playerById = playerById,
                            fallback = MaterialTheme.colorScheme.primary,
                        ),
                        shape = MaterialTheme.shapes.extraSmall,
                    )
                    .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val headerTextColor = playerTextColor(
                    playerId = currentPlayerId,
                    playerById = playerById,
                    fallback = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                    text = if (currentPlayerId == sessionPlayerId) {
                        "You"
                    } else {
                        playerName(currentPlayerId, playerById)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = headerTextColor,
                )
                Row {
                    IconButton(
                        onClick = onBack,
                        enabled = displayedActionIndex > firstActionIndex,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back one action",
                            tint = headerTextColor,
                        )
                    }
                    IconButton(
                        onClick = onReplayLatest,
                        enabled = displayedActionIndex < latestActionIndex,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Replay to latest",
                            tint = headerTextColor,
                        )
                    }
                    IconButton(
                        onClick = onSkipLatest,
                        enabled = displayedActionIndex < latestActionIndex,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Skip to latest",
                            tint = headerTextColor,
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
                    count = visibleStepIndices.size,
                    key = { rowIndex ->
                        steps[visibleStepIndices[visibleStepIndices.lastIndex - rowIndex]].action.actionIndex
                    },
                ) { rowIndex ->
                    val action = steps[visibleStepIndices[visibleStepIndices.lastIndex - rowIndex]].action
                    val isDisplayed = action.actionIndex == displayedActionIndex
                    val actionColor = playerBaseColor(
                        playerId = action.actionLogColorPlayerId(),
                        playerById = playerById,
                        fallback = MaterialTheme.colorScheme.onSurface,
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onActionSelected(action.actionIndex) },
                        color = actionColor.copy(alpha = if (isDisplayed) 0.28f else 0.16f),
                        contentColor = Color.Black,
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(
                            text = describeAction(
                                action = action,
                                mapConfig = mapConfig,
                                sessionPlayerId = sessionPlayerId,
                                playerById = playerById,
                            ),
                            style = if (isDisplayed) {
                                MaterialTheme.typography.titleSmall
                            } else {
                                MaterialTheme.typography.bodySmall
                            },
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun describeAction(
    action: GameAction,
    mapConfig: MapConfig,
    sessionPlayerId: String,
    playerById: Map<String, PlayerView>,
): String {
    fun countryName(countryId: String): String =
        mapConfig.countries.firstOrNull { it.id == countryId }?.name ?: countryId.replace('_', ' ')

    return when (action) {
        is GameAction.StartGame -> "Game Started - ${turnLabel(action.playerId, sessionPlayerId, playerById)}"
        is GameAction.AdjustDraftTroops -> "${countryName(action.country)} ${signed(action.numberTroops)}"
        is GameAction.TargetCountry -> ""
        is GameAction.AttackCountry -> when {
            action.killedPlayerId != null -> {
                "${countryName(action.attackerCountry)} -> ${countryName(action.defenderCountry)} ${attackOutcome(action)}"
            }
            action.resumedDraft ->
                "${countryName(action.attackerCountry)} -> ${countryName(action.defenderCountry)} ${attackOutcome(action)}"
            action.conquered ->
                "${countryName(action.attackerCountry)} -> ${countryName(action.defenderCountry)} ${attackOutcome(action)}"
            else ->
                "${countryName(action.attackerCountry)} -> ${countryName(action.defenderCountry)} ${attackOutcome(action)}"
        }
        is GameAction.AdjustAttackMove -> "${countryName(action.attackerCountry)} -> ${countryName(action.defenderCountry)} ${action.movedTroops}"
        is GameAction.TargetFortifyCountry -> ""
        is GameAction.CancelFortify -> "Fortify canceled"
        is GameAction.FortifyCountry -> "Fortify ${countryName(action.sourceCountry)} -> ${countryName(action.targetCountry)} +${action.numberTroops}"
        is GameAction.TradeCards -> "Trade cards +${action.troopBonus}"
        is GameAction.EndDraft -> "End Draft"
        is GameAction.EndAttack -> "End Attack"
        is GameAction.EndTurn -> turnLabel(action.nextPlayerId, sessionPlayerId, playerById)
    }
}

private fun GameAction.isHiddenInActionLog(): Boolean =
    this is GameAction.TargetCountry || this is GameAction.TargetFortifyCountry

private fun GameAction.actionLogColorPlayerId(): String = when (this) {
    is GameAction.EndTurn -> nextPlayerId
    else -> playerId
}

private fun playerBaseColor(
    playerId: String,
    playerById: Map<String, PlayerView>,
    fallback: Color,
): Color =
    playerById[playerId]
        ?.let { player -> Color(PlayerColorPalettes.colorsFor(player).baseArgb) }
        ?: fallback

private fun playerTextColor(
    playerId: String,
    playerById: Map<String, PlayerView>,
    fallback: Color,
): Color =
    playerById[playerId]
        ?.let { player -> Color(PlayerColorPalettes.colorsFor(player).textArgb) }
        ?: fallback

private fun signed(value: Int): String =
    if (value > 0) "+$value" else value.toString()

private fun attackOutcome(action: GameAction.AttackCountry): String {
    val result = if (action.conquered) "Win" else "Loss"
    return "$result(${action.attackerLosses}/${action.defenderLosses})"
}

private fun turnLabel(
    playerId: String,
    sessionPlayerId: String,
    playerById: Map<String, PlayerView>,
): String {
    if (playerId == sessionPlayerId) {
        return "Your Turn"
    }
    val name = playerName(playerId, playerById)
    val possessive = if (name.endsWith("s")) "$name'" else "$name's"
    return "$possessive Turn"
}

private fun playerName(
    playerId: String,
    playerById: Map<String, PlayerView>,
): String =
    playerById[playerId]?.name ?: playerId
