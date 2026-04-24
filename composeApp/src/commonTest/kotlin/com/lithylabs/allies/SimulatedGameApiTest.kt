package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.test.*
import kotlin.test.*

class SimulatedGameApiTest {

    @Test
    fun `remote play creates setup and starts after timeout`() = runTest {
        val eventBus = LocalEventBus()
        var now = 0L
        val gameApi = SimulatedGameApi(
            lambda = SimulatedGameServiceLambda(
                serverEventBus = eventBus,
                currentTimeMillis = { now },
            )
        )
        val playerId = gameApi.login("annie")

        val setup = gameApi.playRemote(
            playerId = playerId,
            mapConfig = testMapConfig(),
        )

        assertEquals(GameSetupStatus.Waiting, setup.status)
        assertEquals(listOf("annie"), setup.players.map(GameSetupPlayer::name))

        now = 61_000L
        val startedSetup = gameApi.checkRemotePlayStatus(
            setupId = setup.id,
            playerId = playerId,
        )

        assertEquals(GameSetupStatus.Started, startedSetup.status)
        assertNotNull(startedSetup.startedGameId)
    }

    @Test
    fun `simulated api creates game joins and applies actions`() = runTest {
        val eventBus = LocalEventBus()
        val gameApi = SimulatedGameApi(
            lambda = SimulatedGameServiceLambda(
                serverEventBus = eventBus,
            )
        )
        val gameId = gameApi.createGame(
            playerId = -1,
            aiCount = 1,
            mapConfig = testMapConfig(),
        )

        val joinedState = gameApi.joinGame(
            gameId = gameId,
            playerIds = listOf(-1, 0),
        )
        val ownedCountry = joinedState.playerSteps.getValue(-1).last().view.map.entries.first { (_, country) ->
            country.ownerId == -1
        }.key

        val submittedStep = gameApi.submitAction(
            gameId = gameId,
            viewerPlayerId = -1,
            action = GameAction.AdjustDraftTroops(
                actionIndex = GameLogic.nextActionIndex(joinedState.playerSteps.getValue(-1).map(GameViewStep::action)),
                country = ownedCountry,
                numberTroops = 1,
                playerId = -1,
            ),
        )

        val updatedState = gameApi.joinGame(
            gameId = gameId,
            playerIds = listOf(-1, 0),
        )

        assertEquals(GameAction.AdjustDraftTroops::class, submittedStep.action::class)
        assertEquals(
            joinedState.playerSteps.getValue(-1).size + 1,
            updatedState.playerSteps.getValue(-1).size,
        )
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
