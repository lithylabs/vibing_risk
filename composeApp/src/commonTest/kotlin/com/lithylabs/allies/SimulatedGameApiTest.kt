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
        var now = 0L
        val gameApi = SimulatedGameApi(
            lambda = SimulatedGameServiceLambda(
                serverEventBus = eventBus,
                currentTimeMillis = { now },
            )
        )
        val playerId = gameApi.login("remote-player")
        val setup = gameApi.playRemote(
            playerId = playerId,
            mapConfig = testMapConfig(),
        )
        now = 61_000L
        val startedSetup = gameApi.checkRemotePlayStatus(
            setupId = setup.id,
            playerId = playerId,
        )
        val gameId = startedSetup.startedGameId ?: error("Expected setup to start")

        val joinedState = gameApi.joinGame(
            gameId = gameId,
            playerIds = listOf(playerId),
        )
        val ownedCountry = joinedState.playerSteps.getValue(playerId).last().view.map.entries.first { (_, country) ->
            country.ownerId == playerId
        }.key

        val submittedStep = gameApi.submitAction(
            gameId = gameId,
            viewerPlayerId = playerId,
            action = GameAction.AdjustDraftTroops(
                actionIndex = GameLogic.nextActionIndex(joinedState.playerSteps.getValue(playerId).map(GameViewStep::action)),
                country = ownedCountry,
                numberTroops = 1,
                playerId = playerId,
            ),
        )

        val updatedState = gameApi.joinGame(
            gameId = gameId,
            playerIds = listOf(playerId),
        )

        assertEquals(GameAction.AdjustDraftTroops::class, submittedStep.action::class)
        assertEquals(
            joinedState.playerSteps.getValue(playerId).size + 1,
            updatedState.playerSteps.getValue(playerId).size,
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
