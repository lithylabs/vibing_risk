package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

class RemoteClientGameServiceTest {
    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `submit action publishes optimistic update before remote response`() = runTest {
        val eventBus = LocalEventBus()
        var now = 0L
        val delegate = SimulatedGameApi(
            lambda = SimulatedGameServiceLambda(
                serverEventBus = eventBus,
                currentTimeMillis = { now },
            )
        )
        val submitGate = CompletableDeferred<Unit>()
        val delayedGameApi = object : GameApi by delegate {
            override suspend fun submitAction(
                gameId: String,
                viewerPlayerId: Int,
                action: GameAction,
            ): GameViewStep {
                submitGate.await()
                return delegate.submitAction(
                    gameId = gameId,
                    viewerPlayerId = viewerPlayerId,
                    action = action,
                )
            }
        }
        val service = RemoteClientGameService(
            clientEventBus = eventBus,
            gameApi = delayedGameApi,
        )
        val playerId = delegate.login("optimist")
        val setup = delegate.playRemote(
            playerId = playerId,
            mapConfig = testMapConfig(),
        )
        now = 61_000L
        val startedSetup = delegate.checkRemotePlayStatus(
            setupId = setup.id,
            playerId = playerId,
        )
        val gameId = startedSetup.startedGameId ?: error("Expected remote game to start")
        val receivedUpdates = mutableListOf<PlayerGameUpdate>()
        val joined = service.joinGame(
            gameId = gameId,
            playerIds = listOf(playerId),
            updateListener = UpdateListener { message ->
                val gameUpdate = message as? GameUpdateMessage ?: return@UpdateListener
                receivedUpdates += gameUpdate.update
            },
        )
        val latestView = joined.playerSteps.getValue(playerId).last().view
        val ownCountry = latestView.map.entries.first { it.value.ownerId == playerId }.key
        val action = GameAction.AdjustDraftTroops(
            actionIndex = GameLogic.nextActionIndex(joined.playerSteps.getValue(playerId).map(GameViewStep::action)),
            country = ownCountry,
            numberTroops = 1,
            playerId = playerId,
        )

        val submitJob = async {
            service.submitAction(gameId = gameId, action = action)
        }

        runCurrent()

        assertTrue(receivedUpdates.isNotEmpty())
        assertEquals(
            GameAction.AdjustDraftTroops::class,
            receivedUpdates.first().steps.single().action::class,
        )

        submitGate.complete(Unit)
        submitJob.await()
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
            connectedCountries = listOf("a", "c"),
        ),
        MapCountryConfig(
            id = "c",
            name = "C",
            path = "",
            connectedCountries = listOf("b"),
        ),
    ),
)
