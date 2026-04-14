package com.lithylabs.allies

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.pandulapeter.kubriko.*
import com.pandulapeter.kubriko.manager.*
import com.pandulapeter.kubriko.types.*
import kotlinx.coroutines.*
import kotlin.math.*
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun GameScreen(
    modifier: Modifier = Modifier,
    playerCount: Int = GameLogic.DEFAULT_PLAYER_IDS.size,
    soloAgainstAi: Boolean = false,
    onExit: () -> Unit = {},
) {
    val score by remember { mutableIntStateOf(0) }
    val worldMapState by produceState<MapConfig?>(initialValue = null) {
        value = loadMapConfig()
    }
    val worldMap = worldMapState ?: return
    val playerIds = remember(playerCount) {
        GameLogic.DEFAULT_PLAYER_IDS.take(playerCount.coerceIn(GameLogic.MIN_PLAYERS, GameLogic.MAX_PLAYERS))
    }
    val playerControllers = remember(playerIds, soloAgainstAi) {
        playerIds.associateWith { playerId ->
            if (soloAgainstAi && playerId != playerIds.first()) {
                PlayerController.RandomAi
            } else {
                PlayerController.Human
            }
        }
    }
    var gameState by remember(worldMap, playerIds, playerControllers) {
        mutableStateOf(
            GameLogic.initializeBoard(
                mapConfig = worldMap,
                playerIds = playerIds,
                playerControllers = playerControllers,
            )
        )
    }
    val currentState = GameLogic.projectCurrentState(gameState)
    var uiState by remember(worldMap) { mutableStateOf(UiState()) }
    val localPlayerId = playerIds.first()
    var previousActivePlayerIds by remember(worldMap, playerIds) {
        mutableStateOf(activePlayerIds(currentState.map))
    }
    var outcomeOverlay by remember(worldMap, playerIds) {
        mutableStateOf<GameOutcomeOverlayState?>(null)
    }
    val troopSliderState = troopSliderState(
        gameState = gameState,
        currentState = currentState,
        uiState = uiState,
        onUiStateChange = { uiState = it },
        onGameStateChange = { gameState = it },
    )
    val textMeasurer = rememberTextMeasurer()
    val worldMapScene = remember(worldMap, textMeasurer) {
        WorldMapScene(
            worldMap = worldMap,
            currentState = currentState,
            players = gameState.players,
            textMeasurer = textMeasurer,
        )
    }
    SideEffect {
        worldMapScene.update(currentState, uiState)
    }

    val kubriko = remember(worldMap) {
        Kubriko.newInstance(
            ViewportManager.newInstance(
                aspectRatioMode = ViewportManager.AspectRatioMode.Dynamic,
                minimumScaleFactor = GameViewportConfig.MINIMUM_SCALE_FACTOR,
                maximumScaleFactor = GameViewportConfig.MAXIMUM_SCALE_FACTOR,
            ),
            ActorManager.newInstance(
                initialActors = worldMapScene.actors,
            )
        )
    }
    val viewportManager = remember(kubriko) { kubriko.get(ViewportManager::class) }
    val viewportSize by viewportManager.size.collectAsState()
    val viewportTopLeft by viewportManager.topLeft.collectAsState()
    val viewportScaleFactor by viewportManager.scaleFactor.collectAsState()
    var hasAppliedInitialFit by remember(worldMap) { mutableStateOf(false) }

    LaunchedEffect(worldMap, viewportSize, hasAppliedInitialFit) {
        if (!hasAppliedInitialFit && viewportSize != Size.Zero) {
            val fitScale = min(
                viewportSize.width / worldMap.width.toFloat(),
                viewportSize.height / worldMap.height.toFloat(),
            )
            viewportManager.setScaleFactor(fitScale * GameViewportConfig.INITIAL_FIT_SCALE_FACTOR)
            viewportManager.setCameraPosition(
                SceneOffset(
                    Offset(
                        x = worldMap.width.toFloat() * GameViewportConfig.INITIAL_CAMERA_X_OFFSET_FRACTION,
                        y = 0f,
                    )
                )
            )
            hasAppliedInitialFit = true
        }
    }

    DisposableEffect(kubriko) {
        onDispose { kubriko.dispose() }
    }

    LaunchedEffect(currentState.map, localPlayerId) {
        val activePlayerIds = activePlayerIds(currentState.map)
        val eliminatedPlayerIds = previousActivePlayerIds - activePlayerIds
        previousActivePlayerIds = activePlayerIds

        when {
            activePlayerIds.size == 1 && localPlayerId in activePlayerIds -> {
                outcomeOverlay = GameOutcomeOverlayState.Victory(
                    playerLabel = playerLabel(localPlayerId),
                )
            }

            localPlayerId !in activePlayerIds -> {
                outcomeOverlay = GameOutcomeOverlayState.Defeat(
                    playerLabel = playerLabel(localPlayerId),
                )
            }

            eliminatedPlayerIds.isNotEmpty() -> {
                val defeatedPlayerId = eliminatedPlayerIds.first()
                val overlay = GameOutcomeOverlayState.PlayerDefeated(
                    playerLabel = playerLabel(defeatedPlayerId),
                )
                outcomeOverlay = overlay
                delay(3_000.milliseconds)
                if (outcomeOverlay == overlay) {
                    outcomeOverlay = null
                }
            }
        }
    }

    LaunchedEffect(gameState) {
        val activeState = GameLogic.projectCurrentState(gameState)
        if (gameState.players.getValue(activeState.playerId).controller == PlayerController.RandomAi) {
            delay(700.milliseconds)
            runCatching {
                val step = RandomAi.nextStep(gameState, worldMap)
                when (step) {
                    is RandomAiStep.ApplyAction -> playVisibleAiAction(
                        gameState = gameState,
                        mapConfig = worldMap,
                        action = step.action,
                        onUiStateChange = { uiState = it },
                    )
                    RandomAiStep.EndTurn -> RandomAi.applyStep(gameState, worldMap, step)
                }
            }.onSuccess {
                gameState = it
                uiState = UiState()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        KubrikoViewport(
            modifier = Modifier.fillMaxSize(),
            kubriko = kubriko,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(viewportManager) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        viewportManager.addToCameraPosition(
                            Offset(
                                x = -dragAmount.x,
                                y = -dragAmount.y,
                            )
                        )
                    }
                }
                .pointerInput(worldMapScene, viewportTopLeft, viewportScaleFactor, gameState, currentState, uiState) {
                    fun sceneOffset(tapOffset: Offset) = viewportTopLeft + SceneOffset(
                        Offset(
                            x = tapOffset.x / viewportScaleFactor.horizontal,
                            y = tapOffset.y / viewportScaleFactor.vertical,
                        )
                    )

                    fun handleTap(tapOffset: Offset, isDoubleClick: Boolean) {
                        if (gameState.players.getValue(currentState.playerId).controller == PlayerController.RandomAi) {
                            return
                        }
                        val countryId = worldMapScene.countryIdAt(sceneOffset(tapOffset)) ?: return
                        val result = UiLogic.clickCountry(
                            uiState = uiState,
                            currentState = currentState,
                            mapConfig = worldMap,
                            country = countryId,
                            actionIndex = GameLogic.nextActionIndex(gameState),
                            isDoubleClick = isDoubleClick,
                        )
                        uiState = result.uiState
                        result.action?.let { action ->
                            runCatching {
                                GameLogic.applyAction(gameState, worldMap, action)
                            }.onSuccess { updatedGameState ->
                                val resolvedAction = updatedGameState.turns.lastOrNull()?.actions?.lastOrNull()
                                if (resolvedAction is GameAction.AttackCountry && resolvedAction.conquered) {
                                    uiState = uiState.copy(
                                        selectedCountry = resolvedAction.defenderCountry,
                                        targetCountry = null,
                                        troopSliderValue = resolvedAction.movedTroops,
                                    )
                                }
                                gameState = updatedGameState
                            }
                        }
                    }

                    detectTapGestures(
                        onDoubleTap = { tapOffset -> handleTap(tapOffset, isDoubleClick = true) },
                        onTap = { tapOffset -> handleTap(tapOffset, isDoubleClick = false) },
                    )
                }
        )
        ScoreOverlay(score = score)
        TurnOverlay(
            currentState = currentState,
            playerColor = Color(gameState.players.getValue(currentState.playerId).colorArgb),
            modifier = Modifier.align(Alignment.TopCenter),
            onTransition = {
                runCatching {
                    when (currentState.phase) {
                        TurnPhase.Draft -> GameLogic.endDraft(gameState)
                        TurnPhase.Attack -> GameLogic.endAttack(gameState)
                        TurnPhase.Fortify -> GameLogic.endTurn(gameState, mapConfig = worldMap)
                    }
                }.onSuccess {
                    gameState = it
                    uiState = UiState()
                }
            },
        )
        if (currentState.phase == TurnPhase.Draft) {
            CardOverlay(
                cards = GameLogic.currentPlayerCards(gameState),
                nextTradeBonus = gameState.nextCardTradeBonus,
                modifier = Modifier.align(Alignment.TopEnd),
                onTrade = { cards ->
                    runCatching {
                        GameLogic.applyAction(
                            gameState = gameState,
                            mapConfig = worldMap,
                            action = GameAction.TradeCards(
                                actionIndex = GameLogic.nextActionIndex(gameState),
                                cardIds = cards.map { it.id },
                            ),
                        )
                    }.onSuccess {
                        gameState = it
                        uiState = uiState.copy(troopSliderValue = 1)
                    }
                },
            )
        }
        ActionLogOverlay(
            actions = recentActionDescriptions(gameState, worldMap),
            modifier = Modifier.align(Alignment.BottomStart),
        )
        PlayerSummaryOverlay(
            summaries = playerSummaries(gameState, currentState),
            currentPlayerId = currentState.playerId,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
        ZoomControls(
            onZoomIn = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_IN_FACTOR) },
            onZoomOut = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_OUT_FACTOR) },
        )
        troopSliderState?.let {
            TroopSliderOverlay(
                state = it,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        outcomeOverlay?.let { state ->
            GameOutcomeOverlay(
                state = state,
                modifier = Modifier.align(Alignment.Center),
                onDismiss = {
                    if (state.isDismissible) {
                        onExit()
                    }
                },
            )
        }
    }
}

private suspend fun playVisibleAiAction(
    gameState: GameState,
    mapConfig: MapConfig,
    action: GameAction,
    onUiStateChange: (UiState) -> Unit,
): GameState {
    when (action) {
        is GameAction.PlaceTroops -> {
            onUiStateChange(
                UiState(
                    selectedCountry = action.country,
                    troopSliderValue = action.numberTroops,
                )
            )
            delay(500.milliseconds)
        }
        is GameAction.AttackCountry -> {
            onUiStateChange(UiState(selectedCountry = action.attackerCountry))
            delay(500.milliseconds)
            onUiStateChange(
                UiState(
                    selectedCountry = action.attackerCountry,
                    targetCountry = action.defenderCountry,
                )
            )
            delay(500.milliseconds)
        }
        is GameAction.FortifyCountry -> {
            onUiStateChange(UiState(selectedCountry = action.sourceCountry))
            delay(500.milliseconds)
            onUiStateChange(
                UiState(
                    selectedCountry = action.sourceCountry,
                    targetCountry = action.targetCountry,
                    troopSliderValue = action.numberTroops,
                )
            )
            delay(500.milliseconds)
        }
        is GameAction.TargetCountry,
        is GameAction.TradeCards,
        is GameAction.EndDraft,
        is GameAction.EndAttack,
        is GameAction.EndTurn -> delay(500.milliseconds)
    }

    return RandomAi.applyStep(
        gameState = gameState,
        mapConfig = mapConfig,
        step = RandomAiStep.ApplyAction(action),
    )
}

@Composable
private fun ActionLogOverlay(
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

private fun recentActionDescriptions(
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

private data class PlayerSummary(
    val player: PlayerState,
    val countryCount: Int,
    val troopCount: Int,
    val cardCount: Int,
)

@Composable
private fun PlayerSummaryOverlay(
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

private fun playerSummaries(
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

private sealed interface GameOutcomeOverlayState {
    val playerLabel: String
    val isDismissible: Boolean

    data class PlayerDefeated(
        override val playerLabel: String,
    ) : GameOutcomeOverlayState {
        override val isDismissible = false
    }

    data class Defeat(
        override val playerLabel: String,
    ) : GameOutcomeOverlayState {
        override val isDismissible = true
    }

    data class Victory(
        override val playerLabel: String,
    ) : GameOutcomeOverlayState {
        override val isDismissible = true
    }
}

@Composable
private fun GameOutcomeOverlay(
    state: GameOutcomeOverlayState,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
) {
    val title = when (state) {
        is GameOutcomeOverlayState.PlayerDefeated -> "${state.playerLabel} defeated"
        is GameOutcomeOverlayState.Defeat -> "Defeat"
        is GameOutcomeOverlayState.Victory -> "Victory"
    }
    val message = when (state) {
        is GameOutcomeOverlayState.PlayerDefeated -> "${state.playerLabel} has fallen"
        is GameOutcomeOverlayState.Defeat -> "${state.playerLabel} has no countries remaining"
        is GameOutcomeOverlayState.Victory -> "${state.playerLabel} controls the world"
    }
    val containerColor = when (state) {
        is GameOutcomeOverlayState.Defeat -> MaterialTheme.colorScheme.errorContainer
        is GameOutcomeOverlayState.PlayerDefeated,
        is GameOutcomeOverlayState.Victory -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when (state) {
        is GameOutcomeOverlayState.Defeat -> MaterialTheme.colorScheme.onErrorContainer
        is GameOutcomeOverlayState.PlayerDefeated,
        is GameOutcomeOverlayState.Victory -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        modifier = modifier
            .padding(24.dp)
            .widthIn(min = 320.dp, max = 620.dp)
            .then(
                if (state.isDismissible) {
                    Modifier.clickable(onClick = onDismiss)
                } else {
                    Modifier
                }
            ),
        color = containerColor.copy(alpha = 0.96f),
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 36.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.isDismissible) {
                Text(
                    text = "Click to dismiss",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun activePlayerIds(countries: Map<String, CountryState>): Set<Int> =
    countries.values.map { it.ownerId }.toSet()

private fun playerLabel(playerId: Int): String = "Player ${playerId + 1}"

@Composable
private fun CardOverlay(
    cards: List<RiskCard>,
    nextTradeBonus: Int,
    modifier: Modifier = Modifier,
    onTrade: (List<RiskCard>) -> Unit,
) {
    val tradeableSet = GameLogic.firstTradeableSet(cards)
    Surface(
        modifier = modifier
            .padding(12.dp)
            .widthIn(min = 220.dp, max = 320.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Cards ${cards.size}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "+$nextTradeBonus troops",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                text = cards.joinToString(separator = " ") { it.symbol.shortLabel() }.ifBlank { "No cards" },
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                enabled = tradeableSet != null,
                onClick = { tradeableSet?.let(onTrade) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (cards.size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE) "Trade required" else "Trade set")
            }
        }
    }
}

private fun RiskCardSymbol.shortLabel(): String = when (this) {
    RiskCardSymbol.Infantry -> "I"
    RiskCardSymbol.Cavalry -> "C"
    RiskCardSymbol.Artillery -> "A"
    RiskCardSymbol.Wild -> "W"
}

private data class TroopSliderState(
    val label: String,
    val min: Int,
    val max: Int,
    val value: Int,
    val onValueChange: (Int) -> Unit,
)

private fun troopSliderState(
    gameState: GameState,
    currentState: CurrentState,
    uiState: UiState,
    onUiStateChange: (UiState) -> Unit,
    onGameStateChange: (GameState) -> Unit,
): TroopSliderState? {
    val latestAttack = gameState.turns.lastOrNull()?.actions?.lastOrNull() as? GameAction.AttackCountry
    val conqueredAttack = latestAttack
        ?.takeIf { it.conquered }
        ?.takeIf { currentState.phase == TurnPhase.Attack }
        ?.takeIf { uiState.selectedCountry == it.defenderCountry }
    if (conqueredAttack != null) {
        val maxTroops = conqueredAttack.attackerTroops - conqueredAttack.attackerLosses - 1
        if (maxTroops >= 1) {
            return TroopSliderState(
                label = "Move troops",
                min = 1,
                max = maxTroops,
                value = conqueredAttack.movedTroops.coerceIn(1, maxTroops),
                onValueChange = { value ->
                    onGameStateChange(
                        GameLogic.updateConqueredMovedTroops(
                            gameState = gameState,
                            actionIndex = conqueredAttack.actionIndex,
                            movedTroops = value,
                        )
                    )
                    onUiStateChange(uiState.copy(troopSliderValue = value))
                },
            )
        }
    }

    if (currentState.phase == TurnPhase.Draft && currentState.resources > 0) {
        return TroopSliderState(
            label = "Draft troops",
            min = 1,
            max = currentState.resources,
            value = uiState.troopSliderValue.coerceIn(1, currentState.resources),
            onValueChange = { value ->
                onUiStateChange(uiState.copy(troopSliderValue = value))
            },
        )
    }

    if (currentState.phase == TurnPhase.Fortify) {
        val selectedCountry = uiState.selectedCountry ?: return null
        val selectedCountryState = currentState.map[selectedCountry] ?: return null
        if (selectedCountryState.ownerId == currentState.playerId && selectedCountryState.troopCount > 1) {
            val maxTroops = selectedCountryState.troopCount - 1
            return TroopSliderState(
                label = "Fortify troops",
                min = 1,
                max = maxTroops,
                value = uiState.troopSliderValue.coerceIn(1, maxTroops),
                onValueChange = { value ->
                    onUiStateChange(uiState.copy(troopSliderValue = value))
                },
            )
        }
    }

    return null
}

@Composable
private fun TroopSliderOverlay(
    state: TroopSliderState,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .padding(12.dp)
            .widthIn(min = 320.dp, max = 520.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.label,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = state.value.toString(),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (state.max > state.min) {
                Slider(
                    value = state.value.toFloat(),
                    onValueChange = { value -> state.onValueChange(value.roundToInt().coerceIn(state.min, state.max)) },
                    valueRange = state.min.toFloat()..state.max.toFloat(),
                    steps = maxOf(0, state.max - state.min - 1),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SliderQuickButton(label = "Min", value = state.min, state = state)
                SliderQuickButton(label = "25%", value = percentValue(state, 0.25f), state = state)
                SliderQuickButton(label = "50%", value = percentValue(state, 0.50f), state = state)
                SliderQuickButton(label = "75%", value = percentValue(state, 0.75f), state = state)
                SliderQuickButton(label = "Max", value = state.max, state = state)
            }
        }
    }
}

@Composable
private fun SliderQuickButton(
    label: String,
    value: Int,
    state: TroopSliderState,
) {
    OutlinedButton(
        onClick = { state.onValueChange(value.coerceIn(state.min, state.max)) },
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        modifier = Modifier.height(32.dp),
    ) {
        Text(label)
    }
}

private fun percentValue(
    state: TroopSliderState,
    percent: Float,
): Int = (state.max * percent).roundToInt().coerceIn(state.min, state.max)

@Composable
private fun TurnOverlay(
    currentState: CurrentState,
    playerColor: Color,
    modifier: Modifier = Modifier,
    onTransition: () -> Unit,
) {
    val transitionLabel = when (currentState.phase) {
        TurnPhase.Draft -> "End Draft"
        TurnPhase.Attack -> "End Attack"
        TurnPhase.Fortify -> "End Turn"
    }
    val transitionEnabled = currentState.phase != TurnPhase.Draft || currentState.resources == 0

    Surface(
        modifier = modifier.padding(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .background(playerColor, MaterialTheme.shapes.extraSmall),
            )
            Text(
                text = "Player ${currentState.playerId + 1}",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = currentState.phase.name,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (currentState.phase == TurnPhase.Draft) {
                Text(
                    text = "Resources ${currentState.resources}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Button(
                enabled = transitionEnabled,
                onClick = onTransition,
            ) {
                Text(transitionLabel)
            }
        }
    }
}
