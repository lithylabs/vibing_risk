package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteGameClientTest {
    @Test
    fun `optimistic submit uses latest client authoritative view`() = runTest {
        val mapConfig = remoteTestMapConfig()
        val initialView = remoteGameView(
            ownerOfA = "1",
            nextActionIndex = 1,
        )
        val updatedView = remoteGameView(
            ownerOfA = "0",
            resources = 3,
            nextActionIndex = 2,
        )
        val updateStep = GameViewStep(
            action = GameAction.EndTurn(actionIndex = 1, playerId = "1", nextPlayerId = "0"),
            view = updatedView,
        )
        val eventBus = CapturingClientEventBus()
        val gameApi = FakeRemoteGameApi(
            mapConfig = mapConfig,
            initialSteps = listOf(
                GameViewStep(
                    action = GameAction.StartGame(actionIndex = 0),
                    view = initialView,
                )
            ),
            authoritativeBaseStep = updateStep,
        )
        val service = RemoteGameClient(
            clientEventBus = eventBus,
            gameApi = gameApi,
        )
        val receivedUpdates = mutableListOf<PlayerUpdateEvent>()
        backgroundScope.launch {
            service.eventBus.subscribe(object : PlayerUpdateEventListener {
                override fun onPlayerUpdate(event: PlayerUpdateEvent) {
                    receivedUpdates += event
                }
            })
        }
        runCurrent()

        service.joinGame(
            gameId = "remote-test",
            playerId = "0",
        )
        eventBus.emit(playerUpdateOf("0", updateStep))
        runCurrent()

        service.submitAction(
            gameId = "remote-test",
            action = GameAction.AdjustDraftTroops(
                actionIndex = 2,
                country = "a",
                numberTroops = 1,
                playerId = "0",
            ),
        )
        runCurrent()

        assertTrue(receivedUpdates.isNotEmpty())
        assertTrue(service.actions("0").last() is GameAction.AdjustDraftTroops)
        val optimisticView = service.authoritativeGameView("0")
        assertEquals("0", optimisticView.map.getValue("a").ownerId)
        assertEquals(2, optimisticView.map.getValue("a").troopCount)
        assertEquals(2, optimisticView.resources)
    }

    @Test
    fun `join game rejects duplicate join for same remote game`() = runTest {
        val service = RemoteGameClient(
            clientEventBus = CapturingClientEventBus(),
            gameApi = FakeRemoteGameApi(
                mapConfig = remoteTestMapConfig(),
                initialSteps = listOf(
                    GameViewStep(
                        action = GameAction.StartGame(actionIndex = 0),
                        view = remoteGameView(
                            ownerOfA = "0",
                            nextActionIndex = 1,
                        ),
                    )
                ),
                authoritativeBaseStep = GameViewStep(
                    action = GameAction.StartGame(actionIndex = 0),
                    view = remoteGameView(
                        ownerOfA = "0",
                        nextActionIndex = 1,
                    ),
                ),
            ),
        )

        service.joinGame(
            gameId = "remote-test",
            playerId = "0",
        )
        val error = assertFailsWith<IllegalStateException> {
            service.joinGame(
                gameId = "remote-test",
                playerId = "0",
            )
        }

        assertEquals("Remote joinGame can only be called once per remote game remote-test", error.message)
    }

    @Test
    fun `submit recovers when action index does not match client authoritative state`() = runTest {
        val initialStep = GameViewStep(
            action = GameAction.StartGame(actionIndex = 0),
            view = remoteGameView(
                ownerOfA = "0",
                resources = 3,
                nextActionIndex = 1,
            ),
        )
        val gameApi = FakeRemoteGameApi(
            mapConfig = remoteTestMapConfig(),
            initialSteps = listOf(initialStep),
            authoritativeBaseStep = initialStep,
        )
        val service = RemoteGameClient(
            clientEventBus = CapturingClientEventBus(),
            gameApi = gameApi,
        )
        val recoveryEvents = mutableListOf<PlayerUpdateEvent>()
        backgroundScope.launch {
            service.eventBus.subscribe(object : PlayerUpdateEventListener {
                override fun onPlayerUpdate(event: PlayerUpdateEvent) {
                    if (event.isReset) {
                        recoveryEvents += event
                    }
                }
            })
        }
        runCurrent()

        service.joinGame(
            gameId = "remote-test",
            playerId = "0",
        )
        service.submitAction(
            gameId = "remote-test",
            action = GameAction.AdjustDraftTroops(
                actionIndex = 0,
                country = "a",
                numberTroops = 1,
                playerId = "0",
            ),
        )
        runCurrent()
        withTimeout(1_000.milliseconds) {
            while (recoveryEvents.isEmpty()) {
                delay(10.milliseconds)
            }
        }

        assertTrue(gameApi.submittedActions.isEmpty())
        assertEquals(listOf(-1), gameApi.getGameUpdatesAfterActionIndexes)
        assertEquals(listOf(initialStep.action), service.actions("0"))
        assertEquals(initialStep.view, service.authoritativeGameView("0"))
        assertEquals("Expected action index 1, but received 0.", recoveryEvents.single().message)
        assertEquals(ErrorCode.GAME_INVALID_ACTION_INDEX.code, recoveryEvents.single().errorCode)
    }

    @Test
    fun `rejected submit resets to last good authoritative steps`() = runTest {
        val mapConfig = remoteTestMapConfig()
        val initialStep = GameViewStep(
            action = GameAction.StartGame(actionIndex = 0),
            view = remoteGameView(
                ownerOfA = "1",
                nextActionIndex = 1,
            ),
        )
        val lastGoodStep = GameViewStep(
            action = GameAction.EndTurn(actionIndex = 1, playerId = "1", nextPlayerId = "0"),
            view = remoteGameView(
                ownerOfA = "0",
                resources = 3,
                nextActionIndex = 2,
            ),
        )
        val eventBus = CapturingClientEventBus()
        val gameApi = FakeRemoteGameApi(
            mapConfig = mapConfig,
            initialSteps = listOf(initialStep),
            authoritativeBaseStep = lastGoodStep,
            submitResult = SubmitActionResponse(
                update = playerUpdateOf("0", lastGoodStep),
                rejected = true,
                errorMessage = "debug failure",
            ),
        )
        val service = RemoteGameClient(
            clientEventBus = eventBus,
            gameApi = gameApi,
        )
        val recoveryEvents = mutableListOf<PlayerUpdateEvent>()
        backgroundScope.launch {
            service.eventBus.subscribe(object : PlayerUpdateEventListener {
                override fun onPlayerUpdate(event: PlayerUpdateEvent) {
                    if (event.isReset) {
                        recoveryEvents += event
                    }
                }
            })
        }
        runCurrent()

        service.joinGame(
            gameId = "remote-test",
            playerId = "0",
        )
        eventBus.emit(playerUpdateOf("0", lastGoodStep))
        runCurrent()

        service.submitAction(
            gameId = "remote-test",
            action = GameAction.AdjustDraftTroops(
                actionIndex = 2,
                country = "a",
                numberTroops = 1,
                playerId = "0",
            ),
        )
        runCurrent()
        withTimeout(1_000.milliseconds) {
            while (recoveryEvents.isEmpty()) {
                delay(10.milliseconds)
            }
        }

        assertEquals(1, recoveryEvents.size)
        assertEquals("0", recoveryEvents.single().playerId)
        assertEquals(listOf(initialStep.action, lastGoodStep.action), service.actions("0"))
        assertEquals(lastGoodStep.view, service.authoritativeGameView("0"))
        assertEquals(initialStep.action.actionIndex + 1, service.getGameView("0", initialStep.action.actionIndex)?.nextActionIndex)
        assertEquals(lastGoodStep.view, service.getGameView("0", lastGoodStep.action.actionIndex))
        assertEquals("debug failure", recoveryEvents.single().message)
    }
}

private class CapturingClientEventBus : ClientEventBus {
    private var listener: PlayerGameUpdateListener? = null

    override fun subscribeToGame(
        gameId: String,
        playerId: String,
        afterActionIndex: Int,
        listener: PlayerGameUpdateListener,
    ): EventSubscription {
        this.listener = listener
        return EventSubscription { this.listener = null }
    }

    fun emit(update: PlayerGameUpdate) {
        listener?.update(update)
    }
}

private class FakeRemoteGameApi(
    private val mapConfig: MapConfig,
    private val initialSteps: List<GameViewStep>,
    private val authoritativeBaseStep: GameViewStep,
    private val submitResult: SubmitActionResponse? = null,
) : GameApi {
    private val gamePlayService = GamePlayService(
        gameStore = InMemoryGameStore(),
        mapConfigForGame = { mapConfig },
    )
    val submittedActions = mutableListOf<GameAction>()
    val getGameUpdatesAfterActionIndexes = mutableListOf<Int>()

    override suspend fun login(username: String): String = "remote-player"

    override suspend fun playRemote(playerId: String): GameSetup =
        error("Not used")

    override suspend fun checkRemotePlayStatus(
        setupId: String,
        playerId: String,
    ): GameSetup = error("Not used")

    override suspend fun playCancel(
        setupId: String,
        playerId: String,
    ): PlayCancelResult = error("Not used")

    override suspend fun joinGame(
        gameId: String,
        playerId: String,
    ): JoinedGameState =
        JoinedGameState(
            gameId = gameId,
            mapConfig = mapConfig,
            initialUpdate = playerUpdateOf(playerId, *initialSteps.toTypedArray()),
        )

    override suspend fun leaveGame(
        gameId: String,
        playerIds: List<String>,
    ) = Unit

    override suspend fun submitAction(
        gameId: String,
        viewerPlayerId: String,
        action: GameAction,
    ): SubmitActionResponse {
        submittedActions += action
        submitResult?.let { return it }
        val submittedAction = gamePlayService.previewAction(
            currentGameState = GameProjector.projectOptimisticState(authoritativeBaseStep.view, viewerPlayerId),
            previousAction = authoritativeBaseStep.action,
            mapConfig = mapConfig,
            gameId = gameId,
            action = action,
        )
        return SubmitActionResponse(
            update = PlayerGameUpdate(
                playerId = viewerPlayerId,
                latestGameView = GameProjector.projectView(submittedAction.gameState, viewerPlayerId),
                actions = listOf(submittedAction.action),
            ),
        )
    }

    override suspend fun getGameUpdates(
        gameId: String,
        playerId: String,
        afterActionIndex: Int,
    ): PlayerGameUpdate {
        getGameUpdatesAfterActionIndexes += afterActionIndex
        val authoritativeSteps = (initialSteps + authoritativeBaseStep)
            .distinctBy { step -> step.action.actionIndex }
            .sortedBy { step -> step.action.actionIndex }
        return PlayerGameUpdate(
            playerId = playerId,
            latestGameView = authoritativeBaseStep.view,
            actions = authoritativeSteps
                .filter { step -> step.action.actionIndex > afterActionIndex }
                .map(GameViewStep::action),
        )
    }
}

private fun playerUpdateOf(
    playerId: String,
    vararg steps: GameViewStep,
): PlayerGameUpdate =
    PlayerGameUpdate(
        playerId = playerId,
        latestGameView = steps.last().view,
        actions = steps.map(GameViewStep::action),
    )

private fun remoteGameView(
    ownerOfA: String,
    resources: Int = 0,
    nextActionIndex: Int,
): GameView =
    GameView(
        players = listOf(
            PlayerView(id = "0", colorPaletteIndex = 0, controller = PlayerController.Human, cardCount = 0),
            PlayerView(id = "1", colorPaletteIndex = 1, controller = PlayerController.Human, cardCount = 0),
        ),
        map = mapOf(
            "a" to CountryView(ownerId = ownerOfA, troopCount = 1),
            "b" to CountryView(ownerId = "1", troopCount = 1),
        ),
        turnIndex = 0,
        roundNumber = 1,
        currentPlayerId = "0",
        phase = TurnPhase.Draft,
        resources = resources,
        resourceGain = 3,
        nextActionIndex = nextActionIndex,
    )

private fun remoteTestMapConfig(): MapConfig =
    MapConfig(
        width = 100.0,
        height = 100.0,
        countries = listOf(
            MapCountryConfig(
                id = "a",
                name = "A",
                path = "",
                connectedCountries = listOf("b"),
            ),
            MapCountryConfig(
                id = "b",
                name = "B",
                path = "",
                connectedCountries = listOf("a"),
            ),
        ),
    )
