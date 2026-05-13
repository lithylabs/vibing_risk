package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.test.*

class SetupMgrTest {
    @Test
    fun `check remote play status starts timed out setup`() {
        val fixture = setupMgrFixture()
        val playerId = fixture.loginMgr.login("annie")
        val setup = fixture.setupMgr.playRemote(playerId = playerId)

        fixture.clock.now = 61_000L
        val startedSetup = fixture.setupMgr.checkRemotePlayStatus(
            setupId = setup.id,
            playerId = playerId,
        )

        assertEquals(GameSetupStatus.Started, startedSetup.status)
        assertNotNull(startedSetup.startedGameId)
        val game = fixture.gameStore.getGame(startedSetup.startedGameId)
        assertEquals(6, game.currentGameState.players.size)
        assertEquals("annie", game.currentGameState.player(playerId).name)
        assertEquals(1, fixture.gameStore.getActions(startedSetup.startedGameId).size)
    }

    @Test
    fun `play cancel removes player and deletes empty setup`() {
        val fixture = setupMgrFixture()
        val playerId = fixture.loginMgr.login("annie")
        val setup = fixture.setupMgr.playRemote(playerId = playerId)

        val cancelResult = fixture.setupMgr.playCancel(
            setupId = setup.id,
            playerId = playerId,
        )

        assertTrue(cancelResult.setupDeleted)
        assertFailsWith<ErrorCodeException> {
            fixture.gameSetupStore.getSetup(setup.id)
        }
    }
}

private class SetupMgrFixture(
    val loginMgr: LoginMgr,
    val gameSetupStore: GameSetupStore,
    val gameStore: GameStore,
    val setupMgr: SetupMgr,
    val clock: TestClock,
)

private class TestClock(
    var now: Long,
)

private fun setupMgrFixture(): SetupMgrFixture {
    val playerStore = InMemoryPlayerStore()
    val loginMgr = LoginMgr(
        playerStore = playerStore,
        newPlayerId = { "player-1" },
    )
    val gameSetupStore = InMemoryGameSetupStore()
    val gameStore = InMemoryGameStore()
    val clock = TestClock(now = 0L)
    return SetupMgrFixture(
        loginMgr = loginMgr,
        gameSetupStore = gameSetupStore,
        gameStore = gameStore,
        setupMgr = SetupMgr(
            gameSetupStore = gameSetupStore,
            loginMgr = loginMgr,
            gameService = GameService(
                playerStore = playerStore,
                gameStore = gameStore,
                gameSetupStore = gameSetupStore,
            ),
            defaultMapConfig = testMapConfig(),
            currentTimeMillis = { clock.now },
            nextSetupId = { "setup-1" },
            nextGameId = { "remote-1" },
        ),
        clock = clock,
    )
}

private fun testMapConfig() = MapConfig(
    width = 100.0,
    height = 100.0,
    countries = listOf(
        MapCountryConfig(
            id = "a",
            name = "A",
            path = "",
            connectedCountries = listOf("b", "f"),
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
            connectedCountries = listOf("b", "d"),
        ),
        MapCountryConfig(
            id = "d",
            name = "D",
            path = "",
            connectedCountries = listOf("c", "e"),
        ),
        MapCountryConfig(
            id = "e",
            name = "E",
            path = "",
            connectedCountries = listOf("d", "f"),
        ),
        MapCountryConfig(
            id = "f",
            name = "F",
            path = "",
            connectedCountries = listOf("e", "a"),
        ),
    ),
)
