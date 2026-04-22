package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlin.test.*

class GameControllerTest {

    @Test
    fun `controller shows ready after player changes`() {
        val controller = GameController(
            clientGameService = handoffClientGameService(),
            gameId = "test",
            playerIds = listOf(0, 1),
            scope = CoroutineScope(SupervisorJob()),
            initialPlaybackSpeed = PlaybackSpeed.Normal,
        )

        controller.hudController.endPhase()
        controller.hudController.endPhase()
        controller.hudController.endPhase()

        val nextHudState = controller.hudController.state.value
        assertEquals(1, nextHudState.localPlayerId)
        assertEquals(0, nextHudState.currentState.playerId)
        assertTrue(nextHudState.replayState is ReplayState.Ready)
        assertEquals(SwitchOverlayState.Ready(playerId = 1), nextHudState.switchOverlayState)
    }

    @Test
    fun `controller applies updates through joined service state`() {
        val initialState = testGameState(startingResources = 3)
        val draftState = initialState.copy(
            map = initialState.map + ("a" to CountryState(ownerId = 0, troopCount = 4)),
            resources = 2,
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            playerSteps = listOf(0, 1).associateWith { playerId ->
                listOf(step(initialStartTurn(initialState), initialState, playerId))
            },
            activePlayerId = 0,
        )
        val clientGameService = FakeClientGameService(
            joinedState = joinedState,
        ) { action, updateListener ->
            if (action !is GameAction.AdjustDraftTroops) {
                return@FakeClientGameService ClientSubmitActionResult.Rejected("unsupported")
            }
            updateListener.receive(
                GameUpdateMessage(
                    PlayerGameUpdate(
                        playerId = 0,
                        steps = listOf(step(action, draftState, 0)),
                    )
                )
            )
            updateListener.receive(
                GameUpdateMessage(
                    PlayerGameUpdate(
                        playerId = 1,
                        steps = listOf(step(action, draftState, 1)),
                    )
                )
            )
            ClientSubmitActionResult.Accepted(resolvedAction = null)
        }
        val controller = GameController(
            clientGameService = clientGameService,
            gameId = "test",
            playerIds = listOf(0, 1),
            scope = CoroutineScope(SupervisorJob()),
            initialPlaybackSpeed = PlaybackSpeed.Normal,
        )

        val accepted = controller.submitAction(
            GameAction.AdjustDraftTroops(
                actionIndex = 1,
                country = "a",
                numberTroops = 1,
            )
        )

        assertTrue(accepted is GameActionResult.Accepted)
        assertEquals(4, controller.hudController.state.value.gameView.map.getValue("a").troopCount)
        assertEquals(2, controller.hudController.state.value.currentState.resources)
    }

    @Test
    fun `conquer clears stale attack target and selects conquered country`() {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Attack)
        val conqueredState = initialState.copy(
            map = initialState.map +
                ("a" to CountryState(ownerId = 0, troopCount = 2)) +
                ("b" to CountryState(ownerId = 0, troopCount = 1)),
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            playerSteps = mapOf(
                0 to listOf(step(initialStartTurn(initialState), initialState, 0)),
            ),
            activePlayerId = 0,
        )
        val clientGameService = FakeClientGameService(joinedState) { action, updateListener ->
            if (action !is GameAction.AttackCountry) {
                return@FakeClientGameService ClientSubmitActionResult.Rejected("unsupported")
            }
            updateListener.receive(
                GameUpdateMessage(
                    PlayerGameUpdate(
                        playerId = 0,
                        steps = listOf(
                            step(
                                action.copy(
                                    attackerCountry = "a",
                                    defenderCountry = "b",
                                    conquered = true,
                                    movedTroops = 2,
                                    attackerTroops = 3,
                                ),
                                conqueredState,
                                0,
                            )
                        ),
                    )
                )
            )
            ClientSubmitActionResult.Accepted(resolvedAction = null)
        }
        val controller = GameController(
            clientGameService = clientGameService,
            gameId = "test",
            playerIds = listOf(0),
            scope = CoroutineScope(SupervisorJob()),
            initialPlaybackSpeed = PlaybackSpeed.Normal,
        )

        controller.mapController.clickCountry("a", isDoubleClick = false)
        controller.mapController.clickCountry("b", isDoubleClick = true)

        val uiState = controller.mapController.state.value.uiState
        assertEquals("b", uiState.selectedCountry)
        assertNull(uiState.targetCountry)
    }

    @Test
    fun `conquer troop slider previews moved troops on map`() {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Attack)
        val conqueredState = initialState.copy(
            map = initialState.map +
                ("a" to CountryState(ownerId = 0, troopCount = 2)) +
                ("b" to CountryState(ownerId = 0, troopCount = 1)),
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            playerSteps = mapOf(
                0 to listOf(
                    step(initialStartTurn(initialState), initialState, 0),
                    step(
                        GameAction.AttackCountry(
                            actionIndex = 1,
                            attackerCountry = "a",
                            defenderCountry = "b",
                            attackerTroops = 3,
                            attackerLosses = 0,
                            conquered = true,
                            movedTroops = 1,
                        ),
                        conqueredState,
                        0,
                    ),
                ),
            ),
            activePlayerId = 0,
        )
        val clientGameService = FakeClientGameService(joinedState) { action, _ ->
            if (action is GameAction.MoveConqueredTroops) {
                ClientSubmitActionResult.Accepted(resolvedAction = null)
            } else {
                ClientSubmitActionResult.Rejected("unsupported")
            }
        }
        val controller = GameController(
            clientGameService = clientGameService,
            gameId = "test",
            playerIds = listOf(0),
            scope = CoroutineScope(SupervisorJob()),
            initialPlaybackSpeed = PlaybackSpeed.Normal,
        )

        controller.mapController.clickCountry("b", isDoubleClick = false)
        controller.hudController.changeTroopSlider(2)

        val displayState = controller.mapController.state.value.displayState
        assertEquals(1, displayState.map.getValue("a").troopCount)
        assertEquals(2, displayState.map.getValue("b").troopCount)
    }
}

private fun handoffClientGameService(): ClientGameService {
    val initialState = testGameState(startingResources = 0)
    val playerZeroAttack = initialState.copy(phase = TurnPhase.Attack)
    val playerZeroFortify = initialState.copy(phase = TurnPhase.Fortify)
    val playerOneDraft = initialState.copy(
        currentPlayerId = 1,
        phase = TurnPhase.Draft,
    )
    val joinedState = JoinedGameState(
        gameId = "test",
        mapConfig = testMapConfig(),
        playerSteps = mapOf(
            0 to listOf(step(initialStartTurn(initialState), initialState, 0)),
            1 to listOf(step(initialStartTurn(initialState), initialState, 1)),
        ),
        activePlayerId = 0,
    )
    return FakeClientGameService(joinedState) { action, updateListener ->
        when (action) {
            is GameAction.EndDraft -> {
                updateListener.receive(
                    GameUpdateMessage(PlayerGameUpdate(0, listOf(step(action, playerZeroAttack, 0))))
                )
                updateListener.receive(
                    GameUpdateMessage(PlayerGameUpdate(1, listOf(step(action, playerZeroAttack, 1))))
                )
                ClientSubmitActionResult.Accepted(resolvedAction = null)
            }

            is GameAction.EndAttack -> {
                updateListener.receive(
                    GameUpdateMessage(PlayerGameUpdate(0, listOf(step(action, playerZeroFortify, 0))))
                )
                updateListener.receive(
                    GameUpdateMessage(PlayerGameUpdate(1, listOf(step(action, playerZeroFortify, 1))))
                )
                ClientSubmitActionResult.Accepted(resolvedAction = null)
            }

            is GameAction.EndTurn -> {
                val startTurn = GameAction.StartTurn(
                    actionIndex = 4,
                    playerId = 1,
                    roundNumber = 1,
                    resources = 0,
                )
                updateListener.receive(
                    GameUpdateMessage(
                        PlayerGameUpdate(
                            0,
                            listOf(
                                step(action, playerOneDraft, 0),
                                step(startTurn, playerOneDraft, 0),
                            ),
                        )
                    )
                )
                updateListener.receive(
                    GameUpdateMessage(
                        PlayerGameUpdate(
                            1,
                            listOf(
                                step(GameAction.EndDraft(actionIndex = 1), playerZeroAttack, 1),
                                step(GameAction.EndAttack(actionIndex = 2), playerZeroFortify, 1),
                                step(action, playerOneDraft, 1),
                                step(startTurn, playerOneDraft, 1),
                            ),
                        )
                    )
                )
                ClientSubmitActionResult.Accepted(resolvedAction = null)
            }

            else -> ClientSubmitActionResult.Rejected("unsupported")
        }
    }
}

private class FakeClientGameService(
    private val joinedState: JoinedGameState,
    private val submitHandler: (GameAction, UpdateListener) -> ClientSubmitActionResult,
) : ClientGameService {
    override val playerId: Int = joinedState.activePlayerId
    private var updateListener: UpdateListener? = null

    override fun createGame(playerId: Int, numberAis: Int): String = joinedState.gameId

    override fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState {
        this.updateListener = updateListener
        return joinedState
    }

    override fun leaveGame(gameId: String, playerIds: List<Int>) = Unit

    override fun submitAction(gameId: String, action: GameAction): ClientSubmitActionResult =
        submitHandler(action, updateListener ?: error("Missing update listener"))
}

private fun initialStartTurn(initialState: GameState) = GameAction.StartTurn(
    actionIndex = 0,
    playerId = initialState.currentPlayerId,
    roundNumber = initialState.roundNumber,
    resources = initialState.resources,
)

private fun step(
    action: GameAction,
    gameState: GameState,
    viewerPlayerId: Int,
): GameViewStep = GameViewStep(
    action = action,
    view = GameMgr.convertToView(gameState, viewerPlayerId),
)

private fun testMapConfig() = MapConfig(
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

private fun testGameState(
    startingResources: Int = 3,
): GameState {
    val countries = linkedMapOf(
        "a" to CountryState(ownerId = 0, troopCount = 3),
        "b" to CountryState(ownerId = 1, troopCount = 1),
    )
    val players = mapOf(
        0 to PlayerState(id = 0, colorPaletteIndex = 0, controller = PlayerController.Human),
        1 to PlayerState(id = 1, colorPaletteIndex = 1, controller = PlayerController.Human),
    )
    return GameState(
        players = players,
        map = countries,
        playerOrder = listOf(0, 1),
        currentPlayerId = 0,
        roundNumber = 1,
        turnIndex = 0,
        phase = TurnPhase.Draft,
        resources = startingResources,
        resourceGain = startingResources,
        nextCardTradeBonus = 4,
    )
}
