package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlin.test.*

class ClientControllerTest {

    @Test
    fun `client plays only when local player is current`() {
        val host = LocalGameHost(
            initialGameState = testGameState(startingResources = 0),
            mapConfig = testMapConfig(),
        )
        val controller = ClientController(
            initialGameState = host.state.value,
            playerId = 0,
        )

        assertEquals(ClientMode.Playing, controller.viewState.value.mode)

        host.submitAction(GameAction.EndDraft(actionIndex = 0))
        host.submitAction(GameAction.EndAttack(actionIndex = 1))
        host.submitAction(GameAction.EndTurn(actionIndex = 2))
        controller.onHostStateChanged(host.state.value)

        assertEquals(ClientMode.Watching(playerId = 1), controller.viewState.value.mode)
    }

    @Test
    fun `local host applies actions without the screen mutating game state directly`() {
        val host = LocalGameHost(
            initialGameState = testGameState(),
            mapConfig = testMapConfig(),
        )

        val result = host.submitAction(
            GameAction.PlaceTroops(
                actionIndex = 0,
                country = "a",
                numberTroops = 1,
            )
        )

        assertTrue(result is GameActionResult.Accepted)
        assertEquals(4, GameLogic.projectCurrentState(host.state.value).map.getValue("a").troopCount)
    }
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

private fun testGameState(
    startingResources: Int = 3,
): GameState {
    val countries = linkedMapOf(
        "a" to CountryState(ownerId = 0, troopCount = 3),
        "b" to CountryState(ownerId = 1, troopCount = 1),
    )
    return GameState(
        players = mapOf(
            0 to PlayerState(id = 0, colorArgb = 0xFFE53935.toInt()),
            1 to PlayerState(id = 1, colorArgb = 0xFF1E88E5.toInt(), controller = PlayerController.RandomAi),
        ),
        playerOrder = listOf(0, 1),
        initialMap = countries,
        turns = listOf(
            PlayerTurn(
                turnIndex = 0,
                roundNumber = 1,
                playerId = 0,
                startingMap = countries,
                startingResources = startingResources,
                resourceGain = 3,
            )
        ),
    )
}
