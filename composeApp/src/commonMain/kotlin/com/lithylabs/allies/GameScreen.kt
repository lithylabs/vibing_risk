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
import kotlin.math.*

@Composable
fun GameScreen(modifier: Modifier = Modifier) {
    val score by remember { mutableIntStateOf(0) }
    val worldMapState by produceState<MapConfig?>(initialValue = null) {
        value = loadMapConfig()
    }
    val worldMap = worldMapState ?: return
    var gameState by remember(worldMap) { mutableStateOf(GameLogic.initializeBoard(worldMap)) }
    val currentState = GameLogic.projectCurrentState(gameState)
    var uiState by remember(worldMap) { mutableStateOf(UiState()) }
    val textMeasurer = rememberTextMeasurer()
    val worldMapActor = remember(worldMap, textMeasurer) {
        WorldMapActor(
            worldMap = worldMap,
            currentState = currentState,
            players = gameState.players,
            textMeasurer = textMeasurer,
        )
    }
    SideEffect {
        worldMapActor.update(currentState, uiState)
    }

    val kubriko = remember(worldMap) {
        Kubriko.newInstance(
            ViewportManager.newInstance(
                aspectRatioMode = ViewportManager.AspectRatioMode.Dynamic,
            ),
            ActorManager.newInstance(
                initialActors = listOf(
                    worldMapActor,
                ),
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
            viewportManager.setScaleFactor(
                min(
                    viewportSize.width / worldMap.width.toFloat(),
                    viewportSize.height / worldMap.height.toFloat(),
                )
            )
            hasAppliedInitialFit = true
        }
    }

    DisposableEffect(kubriko) {
        onDispose { kubriko.dispose() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        KubrikoViewport(
            modifier = Modifier.fillMaxSize(),
            kubriko = kubriko,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(worldMapActor, viewportTopLeft, viewportScaleFactor, gameState, currentState, uiState) {
                    fun sceneOffset(tapOffset: Offset) = viewportTopLeft + SceneOffset(
                        Offset(
                            x = tapOffset.x / viewportScaleFactor.horizontal,
                            y = tapOffset.y / viewportScaleFactor.vertical,
                        )
                    )

                    fun handleTap(tapOffset: Offset, isDoubleClick: Boolean) {
                        val countryId = worldMapActor.countryIdAt(sceneOffset(tapOffset)) ?: return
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
                                    uiState = UiState(selectedCountry = resolvedAction.defenderCountry)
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
                        TurnPhase.Fortify -> GameLogic.endTurn(gameState)
                    }
                }.onSuccess {
                    gameState = it
                    uiState = UiState()
                }
            },
        )
        ZoomControls(
            onZoomIn = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_IN_FACTOR) },
            onZoomOut = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_OUT_FACTOR) },
        )
    }
}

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
