package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.test.*
import kotlin.test.*

class LocalClientGameServiceTest {
    @Test
    fun `create and join returns player views for human and ai`() = runTest {
        val service = LocalClientGameService(playerId = 7)

        val gameId = service.createGame(playerId = 7, numberAis = 2, mapConfig = testMapConfig())
        val joined = service.joinGame(
            gameId = gameId,
            playerIds = listOf(7, 0, 1),
            updateListener = { },
        )

        assertTrue(gameId.matches(Regex("\\d{4}")))
        assertEquals(gameId, joined.gameId)
        assertEquals(setOf(7, 0, 1), joined.playerSteps.keys)
        assertEquals(7, joined.activePlayerId)
    }

    @Test
    fun `submit action notifies joined listeners through local service`() = runTest {
        val service = LocalClientGameService(playerId = 0)
        val gameId = service.createGame(playerId = 0, numberAis = 1, mapConfig = testMapConfig())
        val receivedUpdates = mutableListOf<PlayerGameUpdate>()
        val joined = service.joinGame(
            gameId = gameId,
            playerIds = listOf(0, 1),
            updateListener = UpdateListener { message ->
                val gameUpdate = message as? GameUpdateMessage ?: return@UpdateListener
                receivedUpdates += gameUpdate.update
            },
        )
        val currentView = joined.playerSteps.getValue(0).last().view
        val ownedCountry = currentView.map.entries.first { it.value.ownerId == 0 }.key
        val nextActionIndex = joined.playerSteps.getValue(0).last().action.actionIndex + 1

        val resolvedAction = service.submitAction(
            gameId = gameId,
            action = GameAction.AdjustDraftTroops(
                actionIndex = nextActionIndex,
                country = ownedCountry,
                numberTroops = 1,
                playerId = 0,
            ),
        )

        assertNull(resolvedAction)
        assertEquals(setOf(0, 1), receivedUpdates.map(PlayerGameUpdate::playerId).toSet())
        assertTrue(receivedUpdates.all { update ->
            update.steps.last().view.phase == TurnPhase.Draft
        })
    }

    @Test
    fun `create game replaces previous local game`() = runTest {
        val service = LocalClientGameService(playerId = 7)
        val firstGameId = service.createGame(playerId = 7, numberAis = 1, mapConfig = testMapConfig())
        val secondGameId = service.createGame(playerId = 7, numberAis = 1, mapConfig = testMapConfig())

        assertNotEquals(firstGameId, secondGameId)
        assertFailsWith<IllegalStateException> {
            service.joinGame(
                gameId = firstGameId,
                playerIds = listOf(7, 0),
                updateListener = { },
            )
        }
        val joined = service.joinGame(
            gameId = secondGameId,
            playerIds = listOf(7, 0),
            updateListener = { },
        )

        assertEquals(secondGameId, joined.gameId)
    }

    @Test
    fun `join game rejects mismatched game id`() = runTest {
        val service = LocalClientGameService(playerId = 7)
        service.createGame(playerId = 7, numberAis = 1, mapConfig = testMapConfig())

        val error = assertFailsWith<IllegalStateException> {
            service.joinGame(
                gameId = "local-missing",
                playerIds = listOf(7, 0),
                updateListener = { },
            )
        }

        assertEquals("Local game local-missing was not found", error.message)
    }

    @Test
    fun `ending turn publishes ai follow up steps to local player`() = runTest {
        val service = LocalClientGameService(playerId = 0)
        val gameId = service.createGame(playerId = 0, numberAis = 1, mapConfig = testMapConfig())
        val receivedUpdates = mutableListOf<PlayerGameUpdate>()
        val joined = service.joinGame(
            gameId = gameId,
            playerIds = listOf(0),
            updateListener = UpdateListener { message ->
                val gameUpdate = message as? GameUpdateMessage ?: return@UpdateListener
                receivedUpdates += gameUpdate.update
            },
        )
        val latestView = joined.playerSteps.getValue(0).last().view
        val ownCountry = latestView.map.entries.first { it.value.ownerId == 0 }.key
        val actionStart = joined.playerSteps.getValue(0).last().action.actionIndex + 1

        service.submitAction(
            gameId = gameId,
            action = GameAction.AdjustDraftTroops(
                actionIndex = actionStart,
                country = ownCountry,
                numberTroops = latestView.resources,
                playerId = 0,
            ),
        )
        service.submitAction(
            gameId = gameId,
            action = GameAction.EndDraft(
                actionIndex = actionStart + 1,
                playerId = 0,
            ),
        )
        service.submitAction(
            gameId = gameId,
            action = GameAction.EndAttack(
                actionIndex = actionStart + 2,
                playerId = 0,
            ),
        )
        service.submitAction(
            gameId = gameId,
            action = GameAction.EndTurn(
                actionIndex = actionStart + 3,
                playerId = 0,
            ),
        )

        assertTrue(receivedUpdates.isNotEmpty())
        val allSteps = receivedUpdates.flatMap { it.steps }
        assertTrue(allSteps.any { it.action is GameAction.EndTurn && it.action.playerId == 0 })
        assertTrue(allSteps.any { it.action.playerId == 1 }, "Expected at least one AI-authored step")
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
