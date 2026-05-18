package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.test.*

class JeffreyContinentGoalTest {
    @Test
    fun `keeps claims above fifty and picks strongest jeffrey claim`() {
        val session = testJeffreySession()
        val mapConfig = continentMapConfig()
        val gameState = continentGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 4),
                "b" to CountryState(ownerId = "0", troopCount = 4),
                "c" to CountryState(ownerId = "1", troopCount = 3),
                "d" to CountryState(ownerId = "2", troopCount = 3),
                "e" to CountryState(ownerId = "0", troopCount = 0),
                "f" to CountryState(ownerId = "0", troopCount = 0),
            ),
        )

        JeffreyContinentGoal.analyze(
            session = session,
            step = GameStep(
                action = GameAction.StartGame(actionIndex = 0, playerId = "0"),
                gameState = gameState,
            ),
            mapConfig = mapConfig,
        )

        assertEquals(
            listOf(
                JeffreyContinentClaim(
                    continentId = "north",
                    playerId = "0",
                    insideTroops = 8,
                    nearbyTroops = 0,
                    strength = 73,
                    isOwned = false,
                )
            ),
            session.context.continentClaims,
        )
        assertEquals(session.context.continentClaims.single(), session.context.pickedContinentClaim)
        assertEquals(setOf("a", "b", "c", "d"), session.context.pickedContinentCountryIds)
    }

    @Test
    fun `owned continent has strength one hundred`() {
        val session = testJeffreySession()
        val mapConfig = continentMapConfig()
        val gameState = continentGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 1),
                "b" to CountryState(ownerId = "0", troopCount = 1),
                "c" to CountryState(ownerId = "0", troopCount = 1),
                "d" to CountryState(ownerId = "0", troopCount = 1),
                "e" to CountryState(ownerId = "1", troopCount = 20),
                "f" to CountryState(ownerId = "2", troopCount = 20),
            ),
        )

        JeffreyContinentGoal.analyze(
            session = session,
            step = GameStep(
                action = GameAction.StartGame(actionIndex = 0, playerId = "0"),
                gameState = gameState,
            ),
            mapConfig = mapConfig,
        )

        assertEquals(100, session.context.pickedContinentClaim?.strength)
        assertEquals(true, session.context.pickedContinentClaim?.isOwned)
    }

    @Test
    fun `nearby only troops do not create kept claims`() {
        val session = testJeffreySession()
        val mapConfig = continentMapConfig()
        val gameState = continentGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "1", troopCount = 1),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "1", troopCount = 1),
                "e" to CountryState(ownerId = "0", troopCount = 20),
                "f" to CountryState(ownerId = "2", troopCount = 1),
            ),
        )

        JeffreyContinentGoal.analyze(
            session = session,
            step = GameStep(
                action = GameAction.StartGame(actionIndex = 0, playerId = "0"),
                gameState = gameState,
            ),
            mapConfig = mapConfig,
        )

        assertNull(session.context.pickedContinentClaim)
        assertEquals(emptySet(), session.context.pickedContinentCountryIds)
        assertTrue(session.context.continentClaims.none { claim -> claim.playerId == "0" })
    }

    @Test
    fun `create objective returns null until continent objective is defined`() {
        val session = testJeffreySession()

        assertNull(JeffreyContinentGoal.createObjective(session))
    }

    @Test
    fun `create objective returns non acting objective for picked continent claim`() {
        val session = testJeffreySession()
        session.context.pickedContinentClaim = JeffreyContinentClaim(
            continentId = "north",
            playerId = "0",
            insideTroops = 8,
            nearbyTroops = 0,
            strength = 73,
            isOwned = false,
        )

        val objective = JeffreyContinentGoal.createObjective(session)

        assertNotNull(objective)
        assertEquals("Continent north", objective.commentName)
        assertEquals(-1, objective.getPhaseStrength(session))
        assertEquals(
            "selectedContinent=north, strength=73, insideTroops=8, nearbyTroops=0, isOwned=false",
            objective.statusReason,
        )
    }

    private fun testJeffreySession(): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
            ),
        )

    private fun continentGameState(
        countries: Map<String, CountryState>,
    ): GameState =
        GameState(
            players = listOf(
                PlayerState(id = "0", colorPaletteIndex = 0),
                PlayerState(id = "1", colorPaletteIndex = 1),
                PlayerState(id = "2", colorPaletteIndex = 2),
            ),
            map = countries,
            turnIndex = 0,
            roundNumber = 1,
            currentPlayerId = "0",
            phase = TurnPhase.Draft,
            playerResources = 0,
            playerResourceGain = 3,
        )

    private fun continentMapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "a", name = "A", path = "", connectedCountries = listOf("b", "e")),
                MapCountryConfig(id = "b", name = "B", path = "", connectedCountries = listOf("a", "c")),
                MapCountryConfig(id = "c", name = "C", path = "", connectedCountries = listOf("b", "d")),
                MapCountryConfig(id = "d", name = "D", path = "", connectedCountries = listOf("c", "f")),
                MapCountryConfig(id = "e", name = "E", path = "", connectedCountries = listOf("a")),
                MapCountryConfig(id = "f", name = "F", path = "", connectedCountries = listOf("d")),
            ),
            continents = listOf(
                ContinentConfig(
                    id = "north",
                    name = "North",
                    countryIds = listOf("a", "b", "c", "d"),
                    troopBonus = 5,
                )
            ),
        )
}
