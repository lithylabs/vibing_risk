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
    combatOverlay: CombatOverlayState?,
    modifier: Modifier = Modifier,
    onPhaseTransition: () -> Unit,
    onTroopSliderChange: (Int) -> Unit,
    onFortify: () -> Unit,
    onCancelFortify: () -> Unit,
    onEndTurn: () -> Unit,
) {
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
                    onFortify = onFortify,
                    onCancelFortify = onCancelFortify,
                    onEndTurn = onEndTurn,
                )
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
            mapState = mapState,
            mapConfig = mapConfig,
            troopSlider = troopSlider,
            combatOverlay = combatOverlay,
            onTroopSliderChange = onTroopSliderChange,
        )

        TurnPhase.Fortify -> FortifyBody(
            mapState = mapState,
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
        AvailableTroopsPanel(
            resources = currentState.resources,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier.weight(2f),
            contentAlignment = Alignment.Center,
        ) {
            when {
                hasSelectedDraftCountry -> {
                    isEditingDefault = false
                    CompactTroopSlider(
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
private fun AvailableTroopsPanel(
    resources: Int,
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
                text = "Available Troops",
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
                text = resources.toString(),
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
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
    mapState: MapUiState,
    mapConfig: MapConfig,
    troopSlider: ClientTroopSlider?,
    combatOverlay: CombatOverlayState?,
    onTroopSliderChange: (Int) -> Unit,
) {
    when {
        troopSlider != null -> CompactTroopSlider(
            state = troopSlider,
            onValueChange = onTroopSliderChange,
        )

        combatOverlay != null -> CombatContent(state = combatOverlay)

        mapState.selectedCountry == null -> InstructionContent(
            title = "Choose attacker",
            text = "Select one of your countries with more than one troop.",
        )

        mapState.targetCountry == null -> InstructionContent(
            title = "Choose target",
            text = "Select an adjacent enemy country from ${countryLabel(mapConfig, mapState.selectedCountry)}.",
        )

        else -> InstructionContent(
            title = "Attack",
            text = "Review the selected countries on the map.",
        )
    }
}

@Composable
private fun FortifyBody(
    mapState: MapUiState,
    troopSlider: ClientTroopSlider?,
    onTroopSliderChange: (Int) -> Unit,
    onFortify: () -> Unit,
    onCancelFortify: () -> Unit,
    onEndTurn: () -> Unit,
) {
    val hasFortifyTarget = mapState.selectedCountry != null && mapState.targetCountry != null
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (troopSlider != null) {
                CompactTroopSlider(
                    state = troopSlider,
                    onValueChange = onTroopSliderChange,
                )
            } else {
                InstructionContent(
                    title = "Fortify or end turn",
                    text = "Select a country to fortify, or end your turn.",
                )
            }
        }
        Column(
            modifier = Modifier.width(132.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (mapState.selectedCountry != null) {
                OutlinedButton(
                    onClick = onCancelFortify,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Cancel")
                }
            }
            Button(
                onClick = if (hasFortifyTarget) onFortify else onEndTurn,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = if (hasFortifyTarget) "Fortify" else "End Turn",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CompactTroopSlider(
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
private fun InstructionContent(
    title: String,
    text: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun countryLabel(
    mapConfig: MapConfig,
    countryId: String?,
): String = countryId
    ?.let { id -> mapConfig.countries.firstOrNull { it.id == id }?.name ?: id.replace('_', ' ') }
    ?: "the selected country"
