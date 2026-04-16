package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.test.*

class ClientControllerTest {

    @Test
    fun `client plays only when local player is current`() {
        val backend = testBackend(testGameState(startingResources = 0), testMapConfig())
        val controller = ClientController(
            actions = backend.actions,
            scope = CoroutineScope(SupervisorJob()),
            submitActionToHost = backend::submitAction,
            mapConfig = testMapConfig(),
            playerId = 0,
        )

        assertEquals(ClientMode.Playing, controller.state.value.mode)

        controller.submitAction(GameAction.EndDraft(actionIndex = 2))
        controller.submitAction(GameAction.EndAttack(actionIndex = 3))
        controller.submitAction(GameAction.EndTurn(actionIndex = 4))

        assertEquals(ClientMode.Watching(playerId = 1), controller.state.value.mode)
    }

    @Test
    fun `game host applies actions without the screen mutating game state directly`() {
        val backend = testBackend(testGameState(), testMapConfig())

        val result = backend.submitAction(
            GameAction.AdjustDraftTroops(
                actionIndex = 2,
                country = "a",
                numberTroops = 1,
            )
        )

        assertTrue(result is GameActionResult.Accepted)
        assertEquals(4, GameLogic.projectActions(backend.actions.value).map.getValue("a").troopCount)
    }

    @Test
    fun `game host processes ai turns immediately after human action`() {
        val backend = testBackend(
            initialGameState = testGameState(
                startingResources = 0,
                playerControllers = mapOf(1 to PlayerController.RandomAi),
            ),
            mapConfig = isolatedMapConfig(),
        )
        val controller = ClientController(
            actions = backend.actions,
            scope = CoroutineScope(SupervisorJob()),
            submitActionToHost = backend::submitAction,
            mapConfig = isolatedMapConfig(),
            playerId = 0,
        )

        controller.submitAction(GameAction.EndDraft(actionIndex = 2))
        controller.submitAction(GameAction.EndAttack(actionIndex = 3))
        controller.submitAction(GameAction.EndTurn(actionIndex = 4))

        assertEquals(ClientMode.Playing, controller.state.value.mode)
        assertTrue(backend.actions.value.any { it.playerId == 1 })
    }
}

private class TestBackend(
    private val commandService: GameCommandService,
    private val gameId: String,
    val actions: StateFlow<List<GameAction>>,
) {
    fun submitAction(action: GameAction): GameActionResult =
        commandService.submitAction(gameId, action)
}

private fun testBackend(
    initialGameState: GameState,
    mapConfig: MapConfig,
): TestBackend {
    val initialActions = GameLogic.initialActions(initialGameState)
    val gameId = "test"
    val broadcaster = StateFlowGameBroadcaster(initialActions)
    val commandService = GameCommandService(
        gameStore = InMemoryGameStore(
            StoredGame(
                id = gameId,
                gameState = initialGameState,
                actions = initialActions,
            )
        ),
        gameBroadcaster = broadcaster,
        mapConfig = mapConfig,
    )
    return TestBackend(commandService, gameId, broadcaster.actions)
}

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

private fun isolatedMapConfig() = MapConfig(
    width = 100.0,
    height = 100.0,
    countries = listOf(
        MapCountryConfig(
            id = "a",
            name = "A",
            path = "",
            connectedCountries = emptyList(),
        ),
        MapCountryConfig(
            id = "b",
            name = "B",
            path = "",
            connectedCountries = emptyList(),
        ),
    ),
)

private fun testGameState(
    startingResources: Int = 3,
    playerControllers: Map<Int, PlayerController> = emptyMap(),
): GameState {
    val countries = linkedMapOf(
        "a" to CountryState(ownerId = 0, troopCount = 3),
        "b" to CountryState(ownerId = 1, troopCount = 1),
    )
    return GameState(
        players = mapOf(
            0 to PlayerState(
                id = 0,
                colorPaletteIndex = 0,
                controller = playerControllers[0] ?: PlayerController.Human,
            ),
            1 to PlayerState(
                id = 1,
                colorPaletteIndex = 1,
                controller = playerControllers[1] ?: PlayerController.Human,
            ),
        ),
        playerOrder = listOf(0, 1),
        map = countries,
        turnIndex = 0,
        roundNumber = 1,
        currentPlayerId = 0,
        phase = TurnPhase.Draft,
        resources = startingResources,
        resourceGain = 3,
    )
}
