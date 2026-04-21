package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlin.test.*

class SimulatedGameApiTest {

    @Test
    fun `simulated api creates remote ai game and applies actions`() {
        val updateSubscriptionHub = LocalUpdateSubscriptionHub()
        val gameApi = SimulatedGameApi(
            lambda = SimulatedGameServiceLambda(
                mapConfig = testMapConfig(),
                updateSubscriptionHub = updateSubscriptionHub,
            )
        )

        val bootstrap = gameApi.createAiGame(
            GameServiceRequest.CreateAiGame(
                aiCount = 1,
            )
        ).bootstrap
        val game = RemoteGame(
            gameApi = gameApi,
            updateSubscriptionHub = updateSubscriptionHub,
            bootstrap = bootstrap,
            scope = CoroutineScope(SupervisorJob()),
            mapConfig = testMapConfig(),
        )
        val activeSession = game.activeSessionController()
        val ownedCountry = bootstrap.initialView.map.entries.first { (_, country) ->
            country.ownerId == bootstrap.playerId
        }.key

        val result = game.submitAction(
            GameAction.AdjustDraftTroops(
                actionIndex = GameLogic.nextActionIndex(activeSession.state.value.actions),
                country = ownedCountry,
                numberTroops = 1,
            )
        )

        assertTrue(result is GameActionResult.Accepted)
        assertEquals(
            bootstrap.initialSteps.size + 1,
            activeSession.state.value.steps.size,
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
