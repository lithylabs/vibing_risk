package com.lithylabs.allies

import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.logic.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.map.*
import com.lithylabs.allies.shared.game.model.player.*
import com.lithylabs.allies.shared.game.model.view.*
import kotlinx.coroutines.*
import kotlin.test.*

class ClientControllerTest {

    @Test
    fun `client shows ready after local player changes`() {
        val game = localGame(testGameState(startingResources = 0), testMapConfig())
        val controller = ClientController(
            game = game,
            scope = CoroutineScope(SupervisorJob()),
            mapConfig = testMapConfig(),
        )

        assertEquals(ClientMode.Playing, controller.state.value.mode)

        controller.submitAction(GameAction.EndDraft(actionIndex = 1))
        controller.submitAction(GameAction.EndAttack(actionIndex = 2))
        controller.submitAction(GameAction.EndTurn(actionIndex = 3))

        assertEquals(1, controller.playerId)
        assertEquals(0, controller.state.value.currentState.playerId)
        assertTrue(
            controller.state.value.replayState is ReplayState.Ready,
            "Expected ready state, was ${controller.state.value.replayState}",
        )
    }

    @Test
    fun `game host applies actions without the screen mutating game state directly`() {
        val game = localGame(testGameState(), testMapConfig())

        val result = game.submitAction(
            GameAction.AdjustDraftTroops(
                actionIndex = 1,
                country = "a",
                numberTroops = 1,
            )
        )

        assertTrue(result is GameActionResult.Accepted)
        assertEquals(
            4,
            GameLogic.projectActions(
                testGameState(),
                game.activeSession.value.steps.value.map(GameStep::action),
            ).map.getValue("a").troopCount,
        )
    }

    @Test
    fun `game host processes ai turns immediately after human action`() {
        val game = LocalGame(
            initialGameState = testGameState(
                startingResources = 0,
                playerControllers = mapOf(1 to PlayerController.RandomAi),
            ),
            mapConfig = isolatedMapConfig(),
        )
        val controller = ClientController(
            game = game,
            scope = CoroutineScope(SupervisorJob()),
            mapConfig = isolatedMapConfig(),
        )

        controller.submitAction(GameAction.EndDraft(actionIndex = 1))
        controller.submitAction(GameAction.EndAttack(actionIndex = 2))
        controller.submitAction(GameAction.EndTurn(actionIndex = 3))

        assertEquals(0, controller.playerId)
        assertEquals(0, controller.state.value.currentState.playerId)
        assertEquals(TurnPhase.Fortify, controller.state.value.currentState.phase)
        assertFalse(controller.state.value.replayState is ReplayState.Ready)
    }

    @Test
    fun `remote session stub updates local action flow where server response would arrive`() {
        val game = remoteGame(testGameState(), testMapConfig())

        val result = game.submitAction(
            GameAction.AdjustDraftTroops(
                actionIndex = 1,
                country = "a",
                numberTroops = 1,
            )
        )

        assertTrue(result is GameActionResult.Accepted)
        assertEquals(
            4,
            GameLogic.projectActions(
                testGameState(),
                game.activeSession.value.steps.value.map(GameStep::action),
            ).map.getValue("a").troopCount,
        )
    }

    @Test
    fun `controller shows ready state from previous player cursor after session switch`() {
        val game = LocalGame(
            initialGameState = testGameState(
                startingResources = 0,
                playerControllers = mapOf(1 to PlayerController.Human),
            ),
            mapConfig = testMapConfig(),
        )
        game.sessionFor(1)
        val controller = ClientController(
            game = game,
            scope = CoroutineScope(SupervisorJob()),
            mapConfig = testMapConfig(),
        )

        controller.submitAction(GameAction.EndDraft(actionIndex = 1))
        controller.submitAction(GameAction.EndAttack(actionIndex = 2))
        controller.submitAction(GameAction.EndTurn(actionIndex = 3))

        assertTrue(
            controller.state.value.replayState is ReplayState.Ready,
            "Expected ready state, was ${controller.state.value.replayState}",
        )
        assertEquals(0, controller.state.value.currentState.playerId)
    }
}

private fun localGame(
    initialGameState: GameState,
    mapConfig: MapConfig,
): LocalGame =
    LocalGame(
        initialGameState = initialGameState,
        mapConfig = mapConfig,
    )

private fun remoteGame(
    initialGameState: GameState,
    mapConfig: MapConfig,
): RemoteGame =
    RemoteGame(
        initialGameState = initialGameState,
        mapConfig = mapConfig,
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
