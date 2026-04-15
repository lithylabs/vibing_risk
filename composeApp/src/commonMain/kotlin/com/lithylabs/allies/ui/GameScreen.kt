package com.lithylabs.allies.ui

import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.*
import com.lithylabs.allies.*
import com.lithylabs.allies.game.*
import com.pandulapeter.kubriko.*
import com.pandulapeter.kubriko.manager.*
import com.pandulapeter.kubriko.types.*
import kotlinx.coroutines.*
import kotlin.math.*
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun GameScreen(
    controller: ClientController,
    worldMap: MapConfig,
    modifier: Modifier = Modifier,
    onExit: () -> Unit = {},
) {
    val score by remember { mutableIntStateOf(0) }
    val clientState by controller.state.collectAsState()
    val gameState = clientState.gameState
    val currentState = clientState.currentState
    val localPlayerId = clientState.playerId
    val uiState = clientState.uiState
    val draftedTroopsByCountry = currentDraftTroopsByCountry(clientState.actions, currentState)
    var previousActivePlayerIds by remember(worldMap, gameState.playerOrder) {
        mutableStateOf(activePlayerIds(currentState.map))
    }
    var outcomeOverlay by remember(worldMap, gameState.playerOrder) {
        mutableStateOf<GameOutcomeOverlayState?>(null)
    }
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
        worldMapScene.update(currentState, uiState, draftedTroopsByCountry)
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
    val actorManager = remember(kubriko) { kubriko.get(ActorManager::class) }
    val viewportSize by viewportManager.size.collectAsState()
    val viewportTopLeft by viewportManager.topLeft.collectAsState()
    val viewportScaleFactor by viewportManager.scaleFactor.collectAsState()
    var hasAppliedInitialFit by remember(worldMap) { mutableStateOf(false) }
    val animationCoordinator = remember(worldMapScene, actorManager, localPlayerId) {
        GameActionAnimationCoordinator(
            localPlayerId = localPlayerId,
            worldMapScene = worldMapScene,
            actorManager = actorManager,
            initialActionCount = clientState.actions.size,
        )
    }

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

    LaunchedEffect(clientState.actions, animationCoordinator) {
        animationCoordinator.update(clientState.actions)
    }

    LaunchedEffect(clientState.uiState, clientState.actions, animationCoordinator) {
        animationCoordinator.updateUiState(clientState.uiState, clientState.actions)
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

    val inputEnabled = clientState.inputEnabled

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
                .pointerInput(worldMapScene, viewportTopLeft, viewportScaleFactor, gameState, currentState, uiState, inputEnabled) {
                    fun sceneOffset(tapOffset: Offset) = viewportTopLeft + SceneOffset(
                        Offset(
                            x = tapOffset.x / viewportScaleFactor.horizontal,
                            y = tapOffset.y / viewportScaleFactor.vertical,
                        )
                    )

                    fun handleTap(tapOffset: Offset, isDoubleClick: Boolean) {
                        if (!inputEnabled) {
                            return
                        }
                        val countryId = worldMapScene.countryIdAt(sceneOffset(tapOffset)) ?: return
                        controller.clickCountry(countryId, isDoubleClick)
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
            playerColor = Color(PlayerColorPalettes.colorsFor(gameState.players.getValue(currentState.playerId)).baseArgb),
            modifier = Modifier.align(Alignment.TopCenter),
            enabled = inputEnabled,
            onTransition = { controller.endPhase() },
        )
        if (currentState.phase == TurnPhase.Draft) {
            CardOverlay(
                cards = GameLogic.currentPlayerCards(gameState),
                nextTradeBonus = gameState.nextCardTradeBonus,
                modifier = Modifier.align(Alignment.TopEnd),
                enabled = inputEnabled,
                onTrade = { cards -> controller.tradeCards(cards) },
            )
        }
        ActionLogOverlay(
            actions = recentActionDescriptions(clientState.actions, worldMap),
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
        if (inputEnabled) clientState.troopSlider?.let {
            TroopSliderOverlay(
                state = it,
                modifier = Modifier.align(Alignment.BottomCenter),
                onValueChange = controller::changeTroopSlider,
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

private fun activePlayerIds(countries: Map<String, CountryState>): Set<Int> =
    countries.values.map { it.ownerId }.toSet()

private fun currentDraftTroopsByCountry(
    actions: List<GameAction>,
    currentState: GameState,
): Map<String, Int> {
    if (currentState.phase != TurnPhase.Draft) {
        return emptyMap()
    }

    val draftStartIndex = actions.indexOfLast { action ->
        when (action) {
            is GameAction.StartTurn -> action.playerId == currentState.playerId
            is GameAction.ResumeDraft -> true
            else -> false
        }
    }
    if (draftStartIndex < 0) {
        return emptyMap()
    }

    val draftedTroopsByCountry = mutableMapOf<String, Int>()
    actions.drop(draftStartIndex + 1)
        .filterIsInstance<GameAction.AdjustDraftTroops>()
        .forEach { action ->
            draftedTroopsByCountry[action.country] = (draftedTroopsByCountry[action.country] ?: 0) + action.numberTroops
        }
    return draftedTroopsByCountry.filterValues { draftedTroops -> draftedTroops > 0 }
}

private fun playerLabel(playerId: Int): String = "Player ${playerId + 1}"
