package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*

@Composable
internal fun PhaseActionWidget(
    currentState: GameView,
    mapState: MapUiState,
    mapConfig: MapConfig,
    playerColor: Color,
    playerDarkColor: Color,
    playerTextColor: Color,
    troopSlider: ClientTroopSlider?,
    pendingKillMove: PendingKillMoveUiState? = null,
    combatOverlay: CombatOverlayState?,
    modifier: Modifier = Modifier,
    onPhaseTransition: () -> Unit,
    onTroopSliderChange: (Int) -> Unit,
    onAttack: () -> Unit,
    onSubmitAttackMove: () -> Unit,
    onFortify: () -> Unit,
    onCancelFortify: () -> Unit,
    onEndTurn: () -> Unit,
) {
    if (pendingKillMove != null) {
        Surface(
            modifier = modifier
                .padding(12.dp)
                .width(520.dp)
                .height(132.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = MaterialTheme.shapes.small,
            tonalElevation = 3.dp,
        ) {
            PendingKillMoveWidget(
                state = pendingKillMove,
                onTroopSliderChange = onTroopSliderChange,
                onConfirm = onSubmitAttackMove,
            )
        }
        return
    }

    Surface(
        modifier = modifier
            .padding(12.dp)
            .width(520.dp)
            .height(132.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 3.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PhaseHeader(
                phase = currentState.phase,
                canAdvanceFromDraft = currentState.resources == 0,
                playerColor = playerColor,
                playerDarkColor = playerDarkColor,
                playerTextColor = playerTextColor,
                onPhaseTransition = onPhaseTransition,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                PhaseBody(
                    currentState = currentState,
                    mapState = mapState,
                    mapConfig = mapConfig,
                    troopSlider = troopSlider,
                    combatOverlay = combatOverlay,
                    onTroopSliderChange = onTroopSliderChange,
                    onAttack = onAttack,
                    onSubmitAttackMove = onSubmitAttackMove,
                    onFortify = onFortify,
                    onCancelFortify = onCancelFortify,
                    onEndTurn = onEndTurn,
                )
            }
        }
    }
}

internal data class PendingKillMoveUiState(
    val attackCountryName: String,
    val conqueredCountryName: String,
    val troopSlider: ClientTroopSlider?,
)

@Composable
private fun PendingKillMoveWidget(
    state: PendingKillMoveUiState,
    onTroopSliderChange: (Int) -> Unit,
    onConfirm: () -> Unit,
) {
    var isSplittingTroops by remember(state.attackCountryName, state.conqueredCountryName) {
        mutableStateOf(false)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        when {
            isSplittingTroops && state.troopSlider != null -> AttackSplitTroopsBody(
                troopSlider = state.troopSlider,
                onTroopSliderChange = onTroopSliderChange,
                onSubmitAttackMove = onConfirm,
            )

            else -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Draft Required",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Confirm troop movement",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    modifier = Modifier.width(132.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = state.troopSlider != null,
                        onClick = { isSplittingTroops = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    ) {
                        Text("Split")
                    }
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    ) {
                        Text("Confirm")
                    }
                }
            }
        }
    }
}

@Composable
private fun PhaseHeader(
    phase: TurnPhase,
    canAdvanceFromDraft: Boolean,
    playerColor: Color,
    playerDarkColor: Color,
    playerTextColor: Color,
    onPhaseTransition: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(playerDarkColor),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        PhaseHeaderButton(
            label = "Draft",
            selected = phase == TurnPhase.Draft,
            enabled = false,
            playerColor = playerColor,
            playerTextColor = playerTextColor,
            modifier = Modifier.weight(1f),
        )
        PhaseHeaderButton(
            label = "Attack",
            selected = phase == TurnPhase.Attack,
            enabled = phase == TurnPhase.Draft && canAdvanceFromDraft,
            playerColor = playerColor,
            playerTextColor = playerTextColor,
            modifier = Modifier.weight(1f),
            onClick = onPhaseTransition,
        )
        PhaseHeaderButton(
            label = "Fortify",
            selected = phase == TurnPhase.Fortify,
            enabled = phase == TurnPhase.Attack,
            playerColor = playerColor,
            playerTextColor = playerTextColor,
            modifier = Modifier.weight(1f),
            onClick = onPhaseTransition,
        )
    }
}

@Composable
private fun PhaseHeaderButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    playerColor: Color,
    playerTextColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val background = when {
        selected -> playerColor
        enabled -> playerColor.copy(alpha = 0.72f)
        else -> Color.Transparent
    }
    val textColor = when {
        selected || enabled -> playerTextColor
        else -> playerTextColor.copy(alpha = 0.58f)
    }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(background)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PhaseBody(
    currentState: GameView,
    mapState: MapUiState,
    mapConfig: MapConfig,
    troopSlider: ClientTroopSlider?,
    combatOverlay: CombatOverlayState?,
    onTroopSliderChange: (Int) -> Unit,
    onAttack: () -> Unit,
    onSubmitAttackMove: () -> Unit,
    onFortify: () -> Unit,
    onCancelFortify: () -> Unit,
    onEndTurn: () -> Unit,
) {
    when (currentState.phase) {
        TurnPhase.Draft -> DraftBody(
            currentState = currentState,
            mapState = mapState,
            troopSlider = troopSlider,
            onTroopSliderChange = onTroopSliderChange,
        )

        TurnPhase.Attack -> AttackBody(
            currentState = currentState,
            mapState = mapState,
            mapConfig = mapConfig,
            troopSlider = troopSlider,
            combatOverlay = combatOverlay,
            onTroopSliderChange = onTroopSliderChange,
            onAttack = onAttack,
            onSubmitAttackMove = onSubmitAttackMove,
        )

        TurnPhase.Fortify -> FortifyBody(
            currentState = currentState,
            mapState = mapState,
            mapConfig = mapConfig,
            troopSlider = troopSlider,
            onTroopSliderChange = onTroopSliderChange,
            onFortify = onFortify,
            onCancelFortify = onCancelFortify,
            onEndTurn = onEndTurn,
        )
    }
}

@Composable
private fun DraftBody(
    currentState: GameView,
    mapState: MapUiState,
    troopSlider: ClientTroopSlider?,
    onTroopSliderChange: (Int) -> Unit,
) {
    var isEditingDefault by remember { mutableStateOf(false) }
    val selectedCountry = mapState.selectedCountry
    val hasSelectedDraftCountry =
        selectedCountry != null &&
            currentState.map[selectedCountry]?.ownerId == currentState.playerId &&
            troopSlider != null
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CountPanel(
            label = "Available Troops",
            value = currentState.resources.toString(),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier.weight(2f),
            contentAlignment = Alignment.Center,
        ) {
            when {
                hasSelectedDraftCountry -> {
                    isEditingDefault = false
                    DraftTroopButtons(
                        state = troopSlider,
                        onValueChange = onTroopSliderChange,
                    )
                }

                isEditingDefault -> DraftDefaultEditor(
                    value = mapState.troopSliderValue.coerceIn(1, 10),
                    onValueChange = onTroopSliderChange,
                    onDone = { isEditingDefault = false },
                )

                currentState.resources == 0 -> DraftDefaultPrompt(
                    text = "Select a country troops were placed on to adjust.",
                    onEdit = { isEditingDefault = true },
                )

                else -> DraftDefaultPrompt(
                    text = "Click a country to place ${
                        mapState.troopSliderValue.coerceAtMost(currentState.resources).coerceAtLeast(1)
                    } troops",
                    onEdit = { isEditingDefault = true },
                )
            }
        }
    }
}

@Composable
private fun DraftTroopButtons(
    state: ClientTroopSlider,
    onValueChange: (Int) -> Unit,
) {
    val value = state.value.coerceIn(state.min, state.max)
    val halfValue = maxOf(1, ceil(state.max / 2.0).toInt()).coerceIn(state.min, state.max)
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = state.label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$value / ${state.max}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DraftTroopButton(label = "+1", targetValue = value + 1, currentValue = value, state = state, onValueChange = onValueChange, modifier = Modifier.weight(1f))
            DraftTroopButton(label = "+2", targetValue = value + 2, currentValue = value, state = state, onValueChange = onValueChange, modifier = Modifier.weight(1f))
            DraftTroopButton(label = "+5", targetValue = value + 5, currentValue = value, state = state, onValueChange = onValueChange, modifier = Modifier.weight(1f))
            DraftTroopButton(label = "+10", targetValue = value + 10, currentValue = value, state = state, onValueChange = onValueChange, modifier = Modifier.weight(1f))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DraftTroopButton(label = "50%", targetValue = halfValue, currentValue = value, state = state, onValueChange = onValueChange, modifier = Modifier.weight(1f))
            DraftTroopButton(label = "100%", targetValue = state.max, currentValue = value, state = state, onValueChange = onValueChange, modifier = Modifier.weight(1f))
            DraftTroopButton(label = "Reset", targetValue = state.min, currentValue = value, state = state, onValueChange = onValueChange, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun DraftTroopButton(
    label: String,
    targetValue: Int,
    currentValue: Int,
    state: ClientTroopSlider,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val coercedTarget = targetValue.coerceIn(state.min, state.max)
    OutlinedButton(
        onClick = { onValueChange(coercedTarget) },
        enabled = coercedTarget != currentValue,
        modifier = modifier.height(32.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun CountPanel(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .weight(2f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DraftDefaultPrompt(
    text: String,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = onEdit,
            modifier = Modifier.height(34.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        ) {
            Text("Edit")
        }
    }
}

@Composable
private fun DraftDefaultEditor(
    value: Int,
    onValueChange: (Int) -> Unit,
    onDone: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Default troops per click",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Button(
                onClick = onDone,
                modifier = Modifier.height(32.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            ) {
                Text("OK")
            }
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { sliderValue -> onValueChange(sliderValue.roundToInt().coerceIn(1, 10)) },
            valueRange = 1f..10f,
            steps = 8,
        )
    }
}

@Composable
private fun AttackBody(
    currentState: GameView,
    mapState: MapUiState,
    mapConfig: MapConfig,
    troopSlider: ClientTroopSlider?,
    combatOverlay: CombatOverlayState?,
    onTroopSliderChange: (Int) -> Unit,
    onAttack: () -> Unit,
    onSubmitAttackMove: () -> Unit,
) {
    var isSplittingTroops by remember { mutableStateOf(false) }
    val attackerCountry = mapState.selectedCountry
    val targetCountry = mapState.targetCountry
    val attackerState = attackerCountry?.let(currentState.map::get)
    val targetState = targetCountry?.let(currentState.map::get)
    when {
        combatOverlay is CombatOverlayState.Result && !isSplittingTroops -> {
            AttackResultBody(
                currentState = currentState,
                result = combatOverlay,
                canSplitTroops = troopSlider != null,
                onSplitTroops = { isSplittingTroops = true },
            )
        }

        isSplittingTroops && troopSlider != null -> {
            AttackSplitTroopsBody(
                troopSlider = troopSlider,
                onTroopSliderChange = onTroopSliderChange,
                onSubmitAttackMove = {
                    isSplittingTroops = false
                    onSubmitAttackMove()
                },
            )
        }

        attackerCountry == null || attackerState == null -> {
            isSplittingTroops = false
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Select country to attack with",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Or click fortify to move to next phase.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        targetCountry == null || targetState == null -> AttackSourceBody(
            attackerCountry = attackerCountry,
            attackerTroops = attackerState.troopCount,
            mapConfig = mapConfig,
        )

        else -> AttackTargetBody(
            attackerCountry = attackerCountry,
            attackerTroops = attackerState.troopCount,
            targetCountry = targetCountry,
            targetTroops = targetState.troopCount,
            mapConfig = mapConfig,
            combatOverlay = combatOverlay,
            onAttack = onAttack,
        )
    }
}

@Composable
private fun AttackResultBody(
    currentState: GameView,
    result: CombatOverlayState.Result,
    canSplitTroops: Boolean,
    onSplitTroops: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AttackResultSummary(
            result = result,
            playersById = currentState.playerById,
            modifier = Modifier.weight(1f),
        )
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Select another country to attack.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (canSplitTroops) {
                Button(
                    onClick = onSplitTroops,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Split Troops")
                }
            }
        }
    }
}

@Composable
private fun AttackSplitTroopsBody(
    troopSlider: ClientTroopSlider,
    onTroopSliderChange: (Int) -> Unit,
    onSubmitAttackMove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            CompactTroopSlider(
                state = troopSlider,
                onValueChange = onTroopSliderChange,
            )
        }
        Button(
            onClick = onSubmitAttackMove,
            modifier = Modifier
                .width(92.dp)
                .height(34.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text("OK")
        }
    }
}

@Composable
private fun AttackSourceBody(
    attackerCountry: String,
    attackerTroops: Int,
    mapConfig: MapConfig,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CountPanel(
            label = countryLabel(mapConfig, attackerCountry),
            value = attackerTroops.toString(),
            modifier = Modifier.weight(1f),
        )
        Column(
            modifier = Modifier.weight(2f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Select target country to get stats.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Double click to attack quickly",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AttackTargetBody(
    attackerCountry: String,
    attackerTroops: Int,
    targetCountry: String,
    targetTroops: Int,
    mapConfig: MapConfig,
    combatOverlay: CombatOverlayState?,
    onAttack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CountPanel(
            label = countryLabel(mapConfig, attackerCountry),
            value = attackerTroops.toString(),
            modifier = Modifier.weight(1f),
        )
        CountPanel(
            label = countryLabel(mapConfig, targetCountry),
            value = targetTroops.toString(),
            modifier = Modifier.weight(1f),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AttackStatsSummary(combatOverlay)
            Button(
                onClick = onAttack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text("Attack")
            }
        }
    }
}

@Composable
private fun AttackStatsSummary(combatOverlay: CombatOverlayState?) {
    when (combatOverlay) {
        is CombatOverlayState.Odds -> {
            CompactStatRow(label = "Win", value = percentText(combatOverlay.percentWin))
        }

        is CombatOverlayState.Result -> {
            CompactStatRow(label = "Result", value = if (combatOverlay.attackerWon) "Won" else "Lost")
            CompactStatRow(label = "Win", value = percentText(combatOverlay.percentWin))
        }

        null -> Text(
            text = "Stats unavailable",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FortifyBody(
    currentState: GameView,
    mapState: MapUiState,
    mapConfig: MapConfig,
    troopSlider: ClientTroopSlider?,
    onTroopSliderChange: (Int) -> Unit,
    onFortify: () -> Unit,
    onCancelFortify: () -> Unit,
    onEndTurn: () -> Unit,
) {
    var isSplittingTroops by remember { mutableStateOf(false) }
    val sourceCountry = mapState.selectedCountry
    val targetCountry = mapState.targetCountry
    val sourceState = sourceCountry?.let(currentState.map::get)
    val targetState = targetCountry?.let(currentState.map::get)
    when {
        sourceCountry == null || sourceState == null -> {
            isSplittingTroops = false
            FortifyNoSelectionBody(onEndTurn = onEndTurn)
        }

        targetCountry == null || targetState == null -> {
            isSplittingTroops = false
            FortifySourceBody(
                sourceCountry = sourceCountry,
                movableTroops = (sourceState.troopCount - 1).coerceAtLeast(0),
                mapConfig = mapConfig,
                onCancelFortify = onCancelFortify,
            )
        }

        isSplittingTroops && troopSlider != null -> FortifySplitTroopsBody(
            troopSlider = troopSlider,
            onTroopSliderChange = onTroopSliderChange,
            onCancelSplit = { isSplittingTroops = false },
            onSubmitFortify = {
                isSplittingTroops = false
                onFortify()
            },
        )

        else -> FortifyTargetBody(
            sourceCountry = sourceCountry,
            targetCountry = targetCountry,
            mapConfig = mapConfig,
            movingTroops = troopSlider?.value ?: mapState.troopSliderValue,
            canSplitTroops = (troopSlider?.max ?: 1) > 1,
            onSplitTroops = { isSplittingTroops = true },
            onCancelFortify = onCancelFortify,
            onFortify = onFortify,
        )
    }
}

@Composable
private fun FortifyNoSelectionBody(
    onEndTurn: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Select country with at least 2 troops to fortify from",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Button(
            onClick = onEndTurn,
            modifier = Modifier
                .padding(top = 6.dp)
                .height(34.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        ) {
            Text("End Turn")
        }
    }
}

@Composable
private fun FortifySourceBody(
    sourceCountry: String,
    movableTroops: Int,
    mapConfig: MapConfig,
    onCancelFortify: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CountPanel(
            label = countryLabel(mapConfig, sourceCountry),
            value = movableTroops.toString(),
            modifier = Modifier.weight(1f),
        )
        Column(
            modifier = Modifier.weight(2f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Select country to fortify to.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = onCancelFortify,
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun FortifyTargetBody(
    sourceCountry: String,
    targetCountry: String,
    mapConfig: MapConfig,
    movingTroops: Int,
    canSplitTroops: Boolean,
    onSplitTroops: () -> Unit,
    onCancelFortify: () -> Unit,
    onFortify: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(2f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Fortify ${countryLabel(mapConfig, sourceCountry)} -> ${countryLabel(mapConfig, targetCountry)}",
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = movingTroops.toString(),
                    style = MaterialTheme.typography.displaySmall,
                    maxLines = 1,
                )
                if (canSplitTroops) {
                    Button(
                        onClick = onSplitTroops,
                        modifier = Modifier.height(34.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    ) {
                        Text("Split Troops")
                    }
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = onCancelFortify,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text("Cancel")
            }
            Button(
                onClick = onFortify,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = "Fortify",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FortifySplitTroopsBody(
    troopSlider: ClientTroopSlider,
    onTroopSliderChange: (Int) -> Unit,
    onCancelSplit: () -> Unit,
    onSubmitFortify: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            CompactTroopSlider(
                state = troopSlider,
                onValueChange = onTroopSliderChange,
            )
        }
        Column(
            modifier = Modifier.width(92.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = onCancelSplit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text("Cancel")
            }
            Button(
                onClick = onSubmitFortify,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = "Fortify",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun CompactTroopSlider(
    state: ClientTroopSlider,
    onValueChange: (Int) -> Unit,
    onDefaultClick: (() -> Unit)? = null,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = state.label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (state.defaultClickValue != null && onDefaultClick != null) {
                TextButton(
                    onClick = onDefaultClick,
                    modifier = Modifier.height(28.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Default ${state.defaultClickValue}")
                }
            }
            Text(
                text = state.value.toString(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (state.max > state.min) {
            Slider(
                value = state.value.toFloat(),
                onValueChange = { value -> onValueChange(value.roundToInt().coerceIn(state.min, state.max)) },
                valueRange = state.min.toFloat()..state.max.toFloat(),
                steps = maxOf(0, state.max - state.min - 1),
            )
        }
    }
}

@Composable
private fun CompactStatRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun percentText(value: Double): String =
    "${value.roundToInt()}%"

private fun countryLabel(
    mapConfig: MapConfig,
    countryId: String?,
): String = countryId
    ?.let { id -> mapConfig.countries.firstOrNull { it.id == id }?.name ?: id.replace('_', ' ') }
    ?: "the selected country"
