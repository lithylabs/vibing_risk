package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class LocalClientGameServiceTest {
    @Test
    fun `create and join returns player views for human and ai`() = runTest {
        val service = LocalClientGameService(playerId = "7")

        val gameId = service.createGame(playerId = "7", numberAis = 2, mapConfig = testMapConfig())
        val joined = service.joinGame(
            gameId = gameId,
            playerId = "7",
        )

        assertTrue(gameId.matches(Regex("\\d{4}")))
        assertEquals(gameId, joined.gameId)
        assertEquals("7", joined.initialSteps.last().view.currentPlayerId)
    }

    @Test
    fun `submit action notifies joined listeners through local service`() = runTest {
        val service = LocalClientGameService(playerId = "0")
        val gameId = service.createGame(playerId = "0", numberAis = 1, mapConfig = testMapConfig())
        val receivedUpdates = mutableListOf<PlayerGameUpdate>()
        backgroundScope.launch {
            service.eventBus.subscribe(object : PlayerUpdateEventListener {
                override fun onPlayerUpdate(event: PlayerUpdateEvent) {
                    receivedUpdates += PlayerGameUpdate(event.playerId, event.steps)
                }
            })
        }
        runCurrent()
        val joined = service.joinGame(
            gameId = gameId,
            playerId = "0",
        )
        service.joinGame(
            gameId = gameId,
            playerId = "Ai0",
        )
        val currentView = joined.initialSteps.last().view
        val ownedCountry = currentView.map.entries.first { it.value.ownerId == "0" }.key
        val nextActionIndex = joined.initialSteps.last().action.actionIndex + 1

        val resolvedAction = service.submitAction(
            gameId = gameId,
            action = GameAction.AdjustDraftTroops(
                actionIndex = nextActionIndex,
                country = ownedCountry,
                numberTroops = 1,
                playerId = "0",
            ),
        )
        runCurrent()

        assertNull(resolvedAction)
        assertEquals(setOf("0", "Ai0"), receivedUpdates.map(PlayerGameUpdate::playerId).toSet())
        assertTrue(receivedUpdates.all { update ->
            update.steps.last().view.phase == TurnPhase.Draft
        })
    }

    @Test
    fun `create game replaces previous local game`() = runTest {
        val service = LocalClientGameService(playerId = "7")
        val firstGameId = service.createGame(playerId = "7", numberAis = 1, mapConfig = testMapConfig())
        val secondGameId = service.createGame(playerId = "7", numberAis = 1, mapConfig = testMapConfig())

        assertNotEquals(firstGameId, secondGameId)
        assertFailsWith<IllegalStateException> {
            service.joinGame(
                gameId = firstGameId,
                playerId = "7",
            )
        }
        val joined = service.joinGame(
            gameId = secondGameId,
            playerId = "7",
        )

        assertEquals(secondGameId, joined.gameId)
    }

    @Test
    fun `join game rejects mismatched game id`() = runTest {
        val service = LocalClientGameService(playerId = "7")
        service.createGame(playerId = "7", numberAis = 1, mapConfig = testMapConfig())

        val error = assertFailsWith<IllegalStateException> {
            service.joinGame(
                gameId = "local-missing",
                playerId = "7",
            )
        }

        assertEquals("Local game local-missing was not found", error.message)
    }

    @Test
    fun `ending turn publishes ai follow up steps to local player`() = runTest {
        val service = LocalClientGameService(playerId = "0")
        val gameId = service.createGame(playerId = "0", numberAis = 1, mapConfig = testMapConfig())
        val receivedUpdates = mutableListOf<PlayerGameUpdate>()
        backgroundScope.launch {
            service.eventBus.subscribe(object : PlayerUpdateEventListener {
                override fun onPlayerUpdate(event: PlayerUpdateEvent) {
                    receivedUpdates += PlayerGameUpdate(event.playerId, event.steps)
                }
            })
        }
        runCurrent()
        val joined = service.joinGame(
            gameId = gameId,
            playerId = "0",
        )
        service.joinGame(
            gameId = gameId,
            playerId = "Ai0",
        )
        val latestView = joined.initialSteps.last().view
        val ownCountry = latestView.map.entries.first { it.value.ownerId == "0" }.key
        val actionStart = joined.initialSteps.last().action.actionIndex + 1

        service.submitAction(
            gameId = gameId,
            action = GameAction.AdjustDraftTroops(
                actionIndex = actionStart,
                country = ownCountry,
                numberTroops = latestView.resources,
                playerId = "0",
            ),
        )
        service.submitAction(
            gameId = gameId,
            action = GameAction.EndDraft(
                actionIndex = actionStart + 1,
                playerId = "0",
            ),
        )
        service.submitAction(
            gameId = gameId,
            action = GameAction.EndAttack(
                actionIndex = actionStart + 2,
                playerId = "0",
            ),
        )
        service.submitAction(
            gameId = gameId,
            action = GameAction.EndTurn(
                actionIndex = actionStart + 3,
                playerId = "0",
            ),
        )
        runCurrent()

        assertTrue(receivedUpdates.isNotEmpty())
        val allSteps = receivedUpdates.flatMap { it.steps }
        assertTrue(allSteps.any { it.action is GameAction.EndTurn && it.action.playerId == "0" })
        assertTrue(allSteps.any { it.action.playerId == "Ai0" }, "Expected at least one AI-authored step")
        assertTrue(receivedUpdates.any { update ->
            update.playerId == "Ai0" && update.steps.any { step -> step.action.playerId == "Ai0" }
        }, "Expected Ai0 to receive its own first AI turn steps")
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
