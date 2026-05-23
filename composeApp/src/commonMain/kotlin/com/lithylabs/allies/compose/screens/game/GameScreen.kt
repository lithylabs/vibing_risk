package com.lithylabs.allies.compose.screens.game

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.compose.screens.game.hud.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.ui.*
import com.pandulapeter.kubriko.*
import com.pandulapeter.kubriko.helpers.*
import com.pandulapeter.kubriko.manager.*
import com.pandulapeter.kubriko.pointerInput.*
import com.pandulapeter.kubriko.types.*
import kotlinx.coroutines.*
import kotlin.math.*
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun GameScreen(
    gameId: String,
    sessionController: PlayerSessionController,
    mapController: MapController,
    hudController: HudController,
    modifier: Modifier = Modifier,
    onExit: () -> Unit = {},
) {
    val sessionState by sessionController.state.collectAsState()
    val mapState by mapController.state.collectAsState()
    val hudState by hudController.state.collectAsState()
    val displayedView = sessionState.displayedView
    val currentState = displayedView
    val worldMap = sessionState.mapConfig
    val playbackSpeed = sessionState.playbackSpeed
    val displayedActions = sessionState.allActionsReference
        .filter { action -> action.actionIndex <= sessionState.displayedActionIndex }
    val displayedAction = sessionState.allActionsReference
        .firstOrNull { action -> action.actionIndex == sessionState.displayedActionIndex }
    val displayedActionPlayer = displayedAction?.let { action -> displayedView.playerById[action.playerId] }
    val displayedActionPlayerName = displayedActionPlayer?.name
        ?: displayedAction?.playerId?.let(::playerLabel)
        ?: ""
    val displayedActionIsAi = displayedActionPlayer?.controller?.isAi() == true
    val localPlayerId = sessionState.playerId
    val displayState = currentState
        .withPendingConqueredTroopMovePreview(displayedActions, mapState)
        .withPendingFortifyPreview(mapState)
    val draftedTroopsByCountry = UiLogic.currentDraftTroopsByCountry(displayedActions, currentState)
    var previousActivePlayerIds by remember(worldMap, displayedView.players) {
        mutableStateOf(activePlayerIds(currentState.map))
    }
    var outcomeOverlay by remember(worldMap, displayedView.players) {
        mutableStateOf<GameOutcomeOverlayState?>(null)
    }
    var showPlayerTurnDialog by remember(worldMap) {
        mutableStateOf(false)
    }
    var showCardsDialog by remember(worldMap) {
        mutableStateOf(false)
    }
    var acknowledgedTurnIndex by remember(worldMap) {
        mutableStateOf<Int?>(null)
    }
    var playerEliminatedDialog by remember(worldMap) {
        mutableStateOf<PlayerEliminatedDialogState?>(null)
    }
    var pendingKillMove by remember(worldMap) {
        mutableStateOf<PlayerEliminatedDialogState?>(null)
    }
    var killTradeDialog by remember(worldMap) {
        mutableStateOf<PlayerEliminatedDialogState?>(null)
    }
    var acknowledgedEliminatedActionIndex by remember(worldMap) {
        mutableStateOf<Int?>(null)
    }
    var transitionPrompt by remember(worldMap, displayedView.players) {
        mutableStateOf<PhaseTransitionPrompt?>(null)
    }
    var dismissedTransitionPromptActionIndex by remember(worldMap, displayedView.players) {
        mutableStateOf<Int?>(null)
    }
    val transitionPromptBaselineActionIndex by remember(worldMap, displayedView.players) {
        mutableIntStateOf(sessionState.latestActionIndex)
    }
    var minimumUserScaleFactor by remember(worldMap) {
        mutableFloatStateOf(GameViewportConfig.MINIMUM_SCALE_FACTOR)
    }
    val currentPlayerCards = UiLogic.currentPlayerCards(displayedView)
    val hasValidCardTrade = GameLogic.firstTradeableSet(currentPlayerCards) != null
    val currentPlayerPalette = PlayerColorPalettes.colorsFor(displayedView.playerById.getValue(currentState.playerId))
    val currentPlayerColor = Color(currentPlayerPalette.baseArgb)
    val currentPlayerDarkColor = Color(currentPlayerPalette.darkArgb)
    val currentPlayerTextColor = Color(currentPlayerPalette.textArgb)
    val textMeasurer = rememberTextMeasurer()
    val worldMapScene = remember(worldMap, textMeasurer) {
        WorldMapScene(
            worldMap = worldMap,
            currentState = currentState,
            players = displayedView.players,
            textMeasurer = textMeasurer,
        )
    }
    val gameInputActor = remember(worldMapScene, mapController, sessionController) {
        GameInputActor(
            worldMapScene = worldMapScene,
            mapController = mapController,
            isInputEnabled = { sessionController.state.value.inputEnabled },
            minimumScaleFactor = { minimumUserScaleFactor },
        )
    }
    SideEffect {
        worldMapScene.update(displayState, mapState, draftedTroopsByCountry)
    }

    val kubriko = remember(worldMap) {
        Kubriko.newInstance(
            ViewportManager.newInstance(
                aspectRatioMode = ViewportManager.AspectRatioMode.Dynamic,
                minimumScaleFactor = GameViewportConfig.MINIMUM_SCALE_FACTOR,
                maximumScaleFactor = GameViewportConfig.MAXIMUM_SCALE_FACTOR,
            ),
            ActorManager.newInstance(
                initialActors = worldMapScene.actors + gameInputActor,
                shouldUpdateActorsWhileNotRunning = true,
            ),
            PointerInputManager.newInstance(),
            tickSource = TickSource.viewportFrames(shouldPauseOnFocusLoss = false),
        )
    }
    val viewportManager = remember(kubriko) { kubriko.get(ViewportManager::class) }
    val actorManager = remember(kubriko) { kubriko.get(ActorManager::class) }
    val viewportSize by viewportManager.size.collectAsState()
    var hasAppliedInitialFit by remember(worldMap) { mutableStateOf(false) }
    val animationCoordinator = remember(worldMapScene, actorManager, localPlayerId, playbackSpeed) {
        GameActionAnimationCoordinator(
            localPlayerId = localPlayerId,
            playbackSpeed = playbackSpeed,
            worldMapScene = worldMapScene,
            actorManager = actorManager,
            initialActionCount = displayedActions.size,
        )
    }

    LaunchedEffect(worldMap, viewportSize, hasAppliedInitialFit) {
        if (!hasAppliedInitialFit && viewportSize != Size.Zero) {
            val fitScale = min(
                viewportSize.width / worldMap.width.toFloat(),
                viewportSize.height / worldMap.height.toFloat(),
            )
            val initialScaleFactor = fitScale * GameViewportConfig.INITIAL_FIT_SCALE_FACTOR
            minimumUserScaleFactor = initialScaleFactor * GameViewportConfig.MINIMUM_USER_SCALE_FACTOR
            viewportManager.setScaleFactor(initialScaleFactor)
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

    LaunchedEffect(displayedActions, animationCoordinator) {
        animationCoordinator.update(displayedView, displayedActions)
    }

    LaunchedEffect(mapState, displayedActions, animationCoordinator) {
        animationCoordinator.updateUiState(mapState, displayedActions)
    }

    LaunchedEffect(displayedActions, localPlayerId) {
        val eliminatedAttack = displayedActions
            .filterIsInstance<GameAction.AttackCountry>()
            .lastOrNull { action -> action.killedPlayerId != null }
            ?: return@LaunchedEffect
        val killedPlayerId = eliminatedAttack.killedPlayerId ?: return@LaunchedEffect
        if (
            eliminatedAttack.playerId == localPlayerId &&
            eliminatedAttack.actionIndex != acknowledgedEliminatedActionIndex
        ) {
            val activePlayerIds = activePlayerIds(currentState.map)
            if (activePlayerIds.size == 1 && localPlayerId in activePlayerIds) {
                playerEliminatedDialog = null
                pendingKillMove = null
                killTradeDialog = null
                acknowledgedEliminatedActionIndex = eliminatedAttack.actionIndex
                return@LaunchedEffect
            }
            playerEliminatedDialog = PlayerEliminatedDialogState.from(
                attack = eliminatedAttack,
                eliminatedPlayerName = displayedView.playerById[killedPlayerId]?.name ?: playerLabel(killedPlayerId),
            )
            acknowledgedEliminatedActionIndex = eliminatedAttack.actionIndex
            if (eliminatedAttack.resumedDraft) {
                acknowledgedTurnIndex = currentState.turnIndex
            }
        }
    }

    LaunchedEffect(currentState.map, localPlayerId, displayedActions) {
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
                val localEliminatingAttack = displayedActions
                    .filterIsInstance<GameAction.AttackCountry>()
                    .lastOrNull { action ->
                        action.playerId == localPlayerId &&
                            action.killedPlayerId == defeatedPlayerId
                    }
                if (localEliminatingAttack != null) {
                    return@LaunchedEffect
                }
                val overlay = GameOutcomeOverlayState.PlayerDefeated(
                    playerLabel = displayedView.playerById[defeatedPlayerId]?.name ?: playerLabel(defeatedPlayerId),
                )
                outcomeOverlay = overlay
                delay(3_000.milliseconds)
                if (outcomeOverlay == overlay) {
                    outcomeOverlay = null
                }
            }
        }
    }

    val inputEnabled = sessionState.inputEnabled

    LaunchedEffect(inputEnabled, currentState.phase, currentState.turnIndex, currentState.playerId) {
        if (
            inputEnabled &&
            currentState.phase == TurnPhase.Draft &&
            activePlayerIds(currentState.map).size > 1 &&
            playerEliminatedDialog == null &&
            pendingKillMove == null &&
            killTradeDialog == null &&
            acknowledgedTurnIndex != currentState.turnIndex
        ) {
            showPlayerTurnDialog = true
            acknowledgedTurnIndex = currentState.turnIndex
        }
    }

    LaunchedEffect(inputEnabled, currentState.phase, currentState.resources, displayedActions) {
        val latestAction = displayedActions.lastOrNull() as? GameAction.AdjustDraftTroops ?: return@LaunchedEffect
        if (
            inputEnabled &&
            currentState.phase == TurnPhase.Draft &&
            currentState.resources == 0 &&
            latestAction.numberTroops > 0 &&
            latestAction.actionIndex > transitionPromptBaselineActionIndex &&
            latestAction.actionIndex != dismissedTransitionPromptActionIndex &&
            transitionPrompt?.actionIndex != latestAction.actionIndex
        ) {
            transitionPrompt = PhaseTransitionPrompt(
                actionIndex = latestAction.actionIndex,
                targetPhase = TurnPhase.Attack,
            )
        }
    }

    fun requestPhaseTransition() {
        transitionPrompt = when (currentState.phase) {
            TurnPhase.Draft -> PhaseTransitionPrompt(
                actionIndex = sessionState.latestActionIndex,
                targetPhase = TurnPhase.Attack,
            )

            TurnPhase.Attack -> {
                hudController.endPhase()
                null
            }

            TurnPhase.Fortify -> {
                hudController.endPhase()
                null
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFE6E8EB))
    ) {
        val rightRailWidth = 300.dp
        val edgePadding = 12.dp
        KubrikoViewport(
            modifier = Modifier.fillMaxSize(),
            kubriko = kubriko,
        )
        GameInfoOverlay(
            gameId = gameId,
            playerId = sessionState.playerId,
            latestActionIndex = sessionState.latestActionIndex,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = rightRailWidth + edgePadding * 2),
        ) {
            TurnOverlay(
                currentState = currentState,
                playerColor = currentPlayerColor,
                textColor = currentPlayerTextColor,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            CardButton(
                cardCount = currentPlayerCards.size,
                hasValidTrade = hasValidCardTrade,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 76.dp, end = edgePadding),
                onClick = { showCardsDialog = true },
            )
            ZoomControls(
                onZoomIn = { viewportManager.multiplyScaleFactor(GameViewportConfig.ZOOM_IN_FACTOR) },
                onZoomOut = {
                    val currentScaleFactor = viewportManager.scaleFactor.value.horizontal
                    viewportManager.setScaleFactor(
                        max(
                            currentScaleFactor * GameViewportConfig.ZOOM_OUT_FACTOR,
                            minimumUserScaleFactor,
                        )
                    )
                },
                modifier = Modifier.padding(end = edgePadding),
            )
            if (inputEnabled) {
                PhaseActionWidget(
                    currentState = currentState,
                    mapState = mapState,
                    mapConfig = worldMap,
                    playerColor = currentPlayerColor,
                    playerDarkColor = currentPlayerDarkColor,
                    playerTextColor = currentPlayerTextColor,
                    troopSlider = hudState.troopSlider,
                    pendingKillMove = pendingKillMove?.toPendingKillMoveUiState(worldMap, mapState),
                    combatOverlay = hudState.combatOverlay,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onPhaseTransition = ::requestPhaseTransition,
                    onTroopSliderChange = { value ->
                        if (pendingKillMove != null) {
                            mapController.setTroopSliderValue(value)
                        } else {
                            hudController.changeTroopSlider(value)
                        }
                    },
                    onAttack = hudController::attackSelectedTarget,
                    onSubmitAttackMove = {
                        val killMove = pendingKillMove
                        if (killMove != null) {
                            hudController.submitAttackMove(
                                attackerCountry = killMove.attackerCountryId,
                                defenderCountry = killMove.conqueredCountryId,
                                movableTroops = killMove.movableTroops,
                            )
                            pendingKillMove = null
                            killTradeDialog = killMove
                        } else {
                            hudController.submitAttackMove()
                        }
                    },
                    onFortify = hudController::submitFortify,
                    onCancelFortify = hudController::cancelFortify,
                    onEndTurn = hudController::endPhase,
                )
            } else if (displayedActionIsAi) {
                AiActionCommentWindow(
                    playerName = displayedActionPlayerName,
                    comment = displayedAction.comment,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(edgePadding)
                .width(rightRailWidth),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlayerSummaryOverlay(
                summaries = playerSummaries(displayedView, currentState),
                currentPlayerId = currentState.playerId,
                modifier = Modifier.fillMaxWidth(),
            )
            ActionLogOverlay(
                actions = sessionState.allActionsReference,
                sessionPlayerId = sessionState.playerId,
                currentPlayerId = currentState.playerId,
                playerById = currentState.playerById,
                playbackSpeed = playbackSpeed,
                displayedActionIndex = sessionState.displayedActionIndex,
                latestActionIndex = sessionState.latestActionIndex,
                lastViewedActionIndex = sessionState.lastViewedActionIndex,
                viewsChangedVersion = sessionState.viewsChangedVersion,
                mapConfig = worldMap,
                modifier = Modifier.fillMaxWidth(),
                onBack = sessionController::showPreviousAction,
                onReplayLatest = sessionController::replayToLatest,
                onPlaybackSpeedChange = sessionController::setPlaybackSpeed,
                onSkipLatest = sessionController::skipToLatest,
                onActionSelected = sessionController::showAction,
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
        hudState.switchOverlayState?.let { switchOverlayState ->
            SwitchOverlay(
                switchOverlayState = switchOverlayState,
                modifier = Modifier.fillMaxSize(),
                onReady = sessionController::ready,
            )
        }
    }
    if (showCardsDialog) {
        CardsDialog(
            cards = currentPlayerCards,
            mapConfig = worldMap,
            playerColor = currentPlayerColor,
            nextTradeBonus = displayedView.nextCardTradeBonus,
            phase = currentState.phase,
            inputEnabled = inputEnabled,
            onDismiss = { showCardsDialog = false },
            onTrade = { cards -> hudController.tradeCards(cards) },
        )
    }
    val currentPlayerEliminatedDialog = playerEliminatedDialog
    if (currentPlayerEliminatedDialog != null) {
        val dialogState = currentPlayerEliminatedDialog
        val gainedCardIds = dialogState.gainedCardIds.toSet()
        val eliminatedPlayerColor = displayedView.playerById[dialogState.eliminatedPlayerId]
            ?.let(PlayerColorPalettes::colorsFor)
            ?.baseArgb
            ?.let(::Color)
            ?: currentPlayerColor
        KillDialog(
            eliminatedPlayerName = dialogState.eliminatedPlayerName,
            gainedCards = currentPlayerCards.filter { card -> card.id in gainedCardIds },
            mapConfig = worldMap,
            playerColor = eliminatedPlayerColor,
            onDismiss = {
                playerEliminatedDialog = null
                if (dialogState.resumedDraft) {
                    pendingKillMove = dialogState
                }
            },
        )
    } else if (killTradeDialog != null) {
        KillTradeDialog(
            cards = currentPlayerCards,
            mapConfig = worldMap,
            playerColor = currentPlayerColor,
            nextTradeBonus = displayedView.nextCardTradeBonus,
            phase = currentState.phase,
            inputEnabled = inputEnabled,
            onDismiss = { killTradeDialog = null },
            onTrade = { cards -> hudController.tradeCards(cards) },
        )
    } else if (showPlayerTurnDialog) {
        PlayerTurnDialog(
            cards = currentPlayerCards,
            countries = currentState.map,
            mapConfig = worldMap,
            playerId = currentState.playerId,
            playerColor = currentPlayerColor,
            currentResources = currentState.resources,
            troopGain = currentState.resourceGain,
            nextTradeBonus = displayedView.nextCardTradeBonus,
            phase = currentState.phase,
            inputEnabled = inputEnabled,
            onDismiss = { showPlayerTurnDialog = false },
            onTrade = { cards -> hudController.tradeCards(cards) },
        )
    }
    transitionPrompt?.let { prompt ->
        PhaseTransitionDialog(
            targetPhase = prompt.targetPhase,
            onConfirm = {
                dismissedTransitionPromptActionIndex = prompt.actionIndex
                transitionPrompt = null
                hudController.endPhase()
            },
            onDismiss = {
                dismissedTransitionPromptActionIndex = prompt.actionIndex
                transitionPrompt = null
            },
        )
    }
    hudState.notificationMessage?.let { message ->
        AlertDialog(
            onDismissRequest = hudController::dismissNotification,
            title = { Text("Game notification") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = hudController::dismissNotification) {
                    Text("OK")
                }
            },
        )
    }
}

private fun activePlayerIds(countries: Map<String, CountryView>): Set<String> =
    countries.values.map { it.ownerId }.toSet()

internal fun GameView.withPendingConqueredTroopMovePreview(
    actions: List<GameAction>,
    mapState: MapUiState,
): GameView {
    if (phase != TurnPhase.Attack) {
        return this
    }

    val selectedCountry = mapState.selectedCountry ?: return this
    val latestAttack = actions
        .filterIsInstance<GameAction.AttackCountry>()
        .lastOrNull()
        ?.takeIf { it.conquered }
        ?.takeIf { !it.resumedDraft }
        ?.takeIf { it.defenderCountry == selectedCountry }
        ?: return this

    val sourceState = map[latestAttack.attackerCountry] ?: return this
    val targetState = map[latestAttack.defenderCountry] ?: return this
    if (sourceState.ownerId != playerId || targetState.ownerId != playerId) {
        return this
    }

    val movableTroops = latestAttack.attackerTroops - latestAttack.attackerLosses
    if (movableTroops <= 1) {
        return this
    }

    val movedTroops = mapState.troopSliderValue.coerceIn(1, movableTroops - 1)
    return copy(
        map = map +
            (latestAttack.attackerCountry to sourceState.copy(troopCount = movableTroops - movedTroops)) +
            (latestAttack.defenderCountry to targetState.copy(troopCount = movedTroops)),
    )
}

internal fun GameView.withPendingFortifyPreview(mapState: MapUiState): GameView {
    if (phase != TurnPhase.Fortify) {
        return this
    }

    val sourceCountry = mapState.selectedCountry ?: return this
    val targetCountry = mapState.targetCountry ?: return this
    if (sourceCountry == targetCountry) {
        return this
    }

    val sourceState = map[sourceCountry] ?: return this
    val targetState = map[targetCountry] ?: return this
    if (sourceState.ownerId != playerId || targetState.ownerId != playerId) {
        return this
    }
    if (sourceState.troopCount <= 1) {
        return this
    }

    val movedTroops = mapState.troopSliderValue.coerceIn(1, sourceState.troopCount - 1)
    return copy(
        map = map + (sourceCountry to sourceState.copy(troopCount = sourceState.troopCount - movedTroops)) +
            (targetCountry to targetState.copy(troopCount = targetState.troopCount + movedTroops)),
    )
}

private fun playerLabel(playerId: String): String = "Player $playerId"

private data class PlayerEliminatedDialogState(
    val actionIndex: Int,
    val eliminatedPlayerId: String,
    val eliminatedPlayerName: String,
    val attackerCountryId: String,
    val conqueredCountryId: String,
    val movableTroops: Int,
    val gainedCardIds: List<String>,
    val resumedDraft: Boolean,
) {
    companion object {
        fun from(
            attack: GameAction.AttackCountry,
            eliminatedPlayerName: String,
        ): PlayerEliminatedDialogState = PlayerEliminatedDialogState(
            actionIndex = attack.actionIndex,
            eliminatedPlayerId = attack.killedPlayerId ?: attack.defenderOwnerId.orEmpty(),
            eliminatedPlayerName = eliminatedPlayerName,
            attackerCountryId = attack.attackerCountry,
            conqueredCountryId = attack.defenderCountry,
            movableTroops = attack.attackerTroops - attack.attackerLosses,
            gainedCardIds = attack.conquestCards,
            resumedDraft = attack.resumedDraft,
        )
    }
}

private fun PlayerEliminatedDialogState.toPendingKillMoveUiState(
    mapConfig: MapConfig,
    mapState: MapUiState,
): PendingKillMoveUiState {
    val maxMoveTroops = movableTroops - 1
    val troopSlider = if (maxMoveTroops >= 1) {
        ClientTroopSlider(
            label = "Move troops",
            min = 1,
            max = maxMoveTroops,
            value = mapState.troopSliderValue.coerceIn(1, maxMoveTroops),
        )
    } else {
        null
    }
    return PendingKillMoveUiState(
        attackCountryName = countryLabel(mapConfig, attackerCountryId),
        conqueredCountryName = countryLabel(mapConfig, conqueredCountryId),
        troopSlider = troopSlider,
    )
}

private fun countryLabel(
    mapConfig: MapConfig,
    countryId: String,
): String = mapConfig.countries.firstOrNull { country -> country.id == countryId }?.name ?: countryId.replace('_', ' ')

private data class PhaseTransitionPrompt(
    val actionIndex: Int,
    val targetPhase: TurnPhase,
)
