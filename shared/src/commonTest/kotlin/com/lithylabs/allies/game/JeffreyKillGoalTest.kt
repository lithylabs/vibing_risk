package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.test.*

class JeffreyKillGoalTest {
    @Test
    fun `creates kill paths until cheapest path kills target player`() {
        val session = testJeffreySession()
        val mapConfig = killPathMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = 0, troopCount = 8),
                "b" to CountryState(ownerId = 1, troopCount = 2),
                "c" to CountryState(ownerId = 1, troopCount = 1),
                "d" to CountryState(ownerId = 2, troopCount = 1),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        val targetKillPaths = session.context.killPaths
            .filter { path -> 1 in path.killedPlayerIds }

        assertEquals(5, targetKillPaths.minOf { path -> path.totalCost })
        assertTrue(
            session.context.killPaths.any { path ->
                1 in path.killedPlayerIds &&
                    path.attackedCountries.map { attackedCountry -> attackedCountry.countryId } == listOf("b", "c") &&
                    path.attackedCountries.map { attackedCountry -> attackedCountry.aggregateCost } == listOf(3, 5) &&
                    path.attackedCountries.last().killedPlayerId == 1
            }
        )
    }

    @Test
    fun `does not route through jeffrey owned countries after path starts`() {
        val session = testJeffreySession()
        val mapConfig = blockedByOwnCountryMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = 0, troopCount = 8),
                "b" to CountryState(ownerId = 1, troopCount = 1),
                "c" to CountryState(ownerId = 0, troopCount = 8),
                "d" to CountryState(ownerId = 1, troopCount = 1),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        assertFalse(
            session.context.killPaths
                .any { path -> 1 in path.killedPlayerIds }
        )
    }

    @Test
    fun `creates paths from owned countries without troop restriction`() {
        val session = testJeffreySession()
        val mapConfig = killPathMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = 0, troopCount = 1),
                "b" to CountryState(ownerId = 1, troopCount = 2),
                "c" to CountryState(ownerId = 1, troopCount = 1),
                "d" to CountryState(ownerId = 2, troopCount = 1),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        assertTrue(
            session.context.killPaths.any { path ->
                path.startCountryId == "a" &&
                    path.attackedCountries.map { attackedCountry -> attackedCountry.countryId } == listOf("b")
            }
        )
    }

    @Test
    fun `create plan returns null until kill planning is defined`() {
        assertNull(JeffreyKillGoal.createPlan(testJeffreySession()))
    }

    private fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        mapConfig: MapConfig,
    ) {
        val step = GameStep(
            action = GameAction.StartGame(actionIndex = 0, playerId = 0),
            gameState = gameState,
        )
        JeffreyBasicAnalyzer.analyze(
            session = session,
            step = step,
            mapConfig = mapConfig,
        )
        JeffreyKillGoal.analyze(
            session = session,
            step = step,
            mapConfig = mapConfig,
        )
    }

    private fun testJeffreySession(): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = 0),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
            ),
        )

    private fun killPathGameState(
        countries: Map<String, CountryState>,
    ): GameState =
        GameState(
            players = listOf(
                PlayerState(id = 0, colorPaletteIndex = 0),
                PlayerState(id = 1, colorPaletteIndex = 1),
                PlayerState(id = 2, colorPaletteIndex = 2),
            ),
            map = countries,
            turnIndex = 0,
            roundNumber = 1,
            currentPlayerId = 0,
            phase = TurnPhase.Draft,
            playerResources = 0,
            playerResourceGain = 3,
        )

    private fun killPathMapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "a", name = "A", path = "", connectedCountries = listOf("b", "d")),
                MapCountryConfig(id = "b", name = "B", path = "", connectedCountries = listOf("a", "c")),
                MapCountryConfig(id = "c", name = "C", path = "", connectedCountries = listOf("b", "d")),
                MapCountryConfig(id = "d", name = "D", path = "", connectedCountries = listOf("a", "c")),
            ),
        )

    private fun blockedByOwnCountryMapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "a", name = "A", path = "", connectedCountries = listOf("b")),
                MapCountryConfig(id = "b", name = "B", path = "", connectedCountries = listOf("a", "c")),
                MapCountryConfig(id = "c", name = "C", path = "", connectedCountries = listOf("b", "d")),
                MapCountryConfig(id = "d", name = "D", path = "", connectedCountries = listOf("c")),
            ),
        )
}
