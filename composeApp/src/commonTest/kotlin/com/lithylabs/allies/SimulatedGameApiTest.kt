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
    fun `simulated api creates game joins and applies actions`() = runTest {
        val updateSubscriptionHub = LocalUpdateSubscriptionHub()
        val gameApi = SimulatedGameApi(
            lambda = SimulatedGameServiceLambda(
                updateSubscriptionHub = updateSubscriptionHub,
            )
        )
        val gameId = gameApi.createGame(
            GameServiceRequest.CreateGame(
                playerId = -1,
                aiCount = 1,
                mapConfig = testMapConfig(),
            )
        ).gameId

        val joinedState = gameApi.joinGame(
            GameServiceRequest.JoinGame(
                gameId = gameId,
                playerIds = listOf(-1, 0),
            )
        ).state
        val ownedCountry = joinedState.playerSteps.getValue(-1).last().view.map.entries.first { (_, country) ->
            country.ownerId == -1
        }.key

        val accepted = gameApi.submitAction(
            GameServiceRequest.SubmitAction(
                gameId = gameId,
                viewerPlayerId = -1,
                action = GameAction.AdjustDraftTroops(
                    actionIndex = GameLogic.nextActionIndex(joinedState.playerSteps.getValue(-1).map(GameViewStep::action)),
                    country = ownedCountry,
                    numberTroops = 1,
                    playerId = -1,
                ),
            )
        ).accepted

        val updatedState = gameApi.joinGame(
            GameServiceRequest.JoinGame(
                gameId = gameId,
                playerIds = listOf(-1, 0),
            )
        ).state

        assertTrue(accepted)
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
