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
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

@Composable
internal fun ActionLogOverlay(
    actions: List<GameAction>,
    sessionPlayerId: String,
    currentPlayerId: String,
    playerById: Map<String, PlayerView>,
    playbackSpeed: PlaybackSpeed,
    displayedActionIndex: Int,
    latestActionIndex: Int,
    lastViewedActionIndex: Int,
    viewsChangedVersion: Int,
    mapConfig: MapConfig,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onReplayLatest: () -> Unit,
    onPlaybackSpeedChange: (PlaybackSpeed) -> Unit,
    onSkipLatest: () -> Unit,
    onActionSelected: (Int) -> Unit,
) {
    val firstActionIndex = actions.firstOrNull()?.actionIndex ?: 0
    val viewedStepCount = remember(lastViewedActionIndex, viewsChangedVersion) {
        actions.indexOfLast { action -> action.actionIndex <= lastViewedActionIndex } + 1
    }
    val visibleStepIndices = remember(actions, viewedStepCount, viewsChangedVersion) {
        (0 until viewedStepCount)
            .filter { index -> !actions[index].isHiddenInActionLog() }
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
            Column(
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
                    .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val headerTextColor = playerTextColor(
                    playerId = currentPlayerId,
                    playerById = playerById,
                    fallback = MaterialTheme.colorScheme.onPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.titleSmall,
                        color = headerTextColor,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                        TextButton(
                            onClick = { onPlaybackSpeedChange(playbackSpeed.next()) },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = headerTextColor,
                                disabledContentColor = headerTextColor.copy(alpha = 0.38f),
                            ),
                        ) {
                            Text(
                                text = playbackSpeed.shortLabel(),
                                style = MaterialTheme.typography.labelMedium,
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
                Text(
                    text = if (currentPlayerId == sessionPlayerId) {
                        "You"
                    } else {
                        playerName(currentPlayerId, playerById)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = headerTextColor.copy(alpha = 0.9f),
                )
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
                        actions[visibleStepIndices[visibleStepIndices.lastIndex - rowIndex]].actionIndex
                    },
                ) { rowIndex ->
                    val action = actions[visibleStepIndices[visibleStepIndices.lastIndex - rowIndex]]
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

private fun PlaybackSpeed.next(): PlaybackSpeed =
    PlaybackSpeed.entries[(ordinal + 1) % PlaybackSpeed.entries.size]

private fun PlaybackSpeed.shortLabel(): String =
    when (this) {
        PlaybackSpeed.Slow -> "0.5x"
        PlaybackSpeed.Normal -> "1x"
        PlaybackSpeed.Fast -> "2x"
        PlaybackSpeed.Zippy -> "10x"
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
