package com.lithylabs.allies

import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.*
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
                .pointerInput(worldMapActor, viewportTopLeft, viewportScaleFactor) {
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
                            }.onSuccess {
                                gameState = it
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
        ZoomControls(
            onZoomIn = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_IN_FACTOR) },
            onZoomOut = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_OUT_FACTOR) },
        )
    }
}
