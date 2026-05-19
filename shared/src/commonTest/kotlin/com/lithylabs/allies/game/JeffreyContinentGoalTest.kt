package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*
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
                    strongestOpponentInsideTroops = 3,
                    troopsToConquer = 6,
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
    fun `create objective explains missing continent claim`() {
        val session = testJeffreySession()
        val objective = JeffreyContinentGoal.createObjective(session)

        assertEquals("Continent", objective.commentName)
        assertEquals("no continent claim above 50", objective.statusReason)
        assertEquals(-1, objective.getPhaseStrength(session))
    }

    @Test
    fun `create objective returns non acting objective for picked continent claim`() {
        val session = testJeffreySession()
        session.context.pickedContinentClaim = JeffreyContinentClaim(
            continentId = "north",
            playerId = "0",
            insideTroops = 8,
            nearbyTroops = 0,
            strongestOpponentInsideTroops = 3,
            troopsToConquer = 6,
            strength = 73,
            isOwned = false,
        )

        val objective = JeffreyContinentGoal.createObjective(session)

        assertNotNull(objective)
        assertEquals("Continent north", objective.commentName)
        assertEquals(-1, objective.getPhaseStrength(session))
        assertEquals(
            "selectedContinent=north, strength=73, insideTroops=8, nearbyTroops=0, strongestOpponentInsideTroops=3, troopsToConquer=6, isOwned=false",
            objective.statusReason,
        )
    }

    @Test
    fun `opponent nearby troops do not block claims and cheapest continent is picked`() {
        val session = testJeffreySession()
        val mapConfig = MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "africaMine", name = "Africa Mine", path = "", connectedCountries = listOf("africaFive", "outsideEnemy")),
                MapCountryConfig(id = "africaFive", name = "Africa Five", path = "", connectedCountries = listOf("africaMine", "africaTwo")),
                MapCountryConfig(id = "africaTwo", name = "Africa Two", path = "", connectedCountries = listOf("africaFive")),
                MapCountryConfig(id = "outsideEnemy", name = "Outside Enemy", path = "", connectedCountries = listOf("africaMine")),
                MapCountryConfig(id = "naMine", name = "NA Mine", path = "", connectedCountries = listOf("naEight")),
                MapCountryConfig(id = "naEight", name = "NA Eight", path = "", connectedCountries = listOf("naMine", "naSix")),
                MapCountryConfig(id = "naSix", name = "NA Six", path = "", connectedCountries = listOf("naEight", "naFourA")),
                MapCountryConfig(id = "naFourA", name = "NA Four A", path = "", connectedCountries = listOf("naSix", "naFourB")),
                MapCountryConfig(id = "naFourB", name = "NA Four B", path = "", connectedCountries = listOf("naFourA")),
            ),
            continents = listOf(
                ContinentConfig(
                    id = "africa",
                    name = "Africa",
                    countryIds = listOf("africaMine", "africaFive", "africaTwo"),
                    troopBonus = 3,
                ),
                ContinentConfig(
                    id = "northAmerica",
                    name = "North America",
                    countryIds = listOf("naMine", "naEight", "naSix", "naFourA", "naFourB"),
                    troopBonus = 5,
                ),
            ),
        )
        val gameState = continentGameState(
            players = listOf(
                PlayerState(id = "0", colorPaletteIndex = 0),
                PlayerState(id = "1", colorPaletteIndex = 1),
                PlayerState(id = "2", colorPaletteIndex = 2),
                PlayerState(id = "3", colorPaletteIndex = 3),
                PlayerState(id = "4", colorPaletteIndex = 4),
            ),
            countries = linkedMapOf(
                "africaMine" to CountryState(ownerId = "0", troopCount = 9),
                "africaFive" to CountryState(ownerId = "1", troopCount = 5),
                "africaTwo" to CountryState(ownerId = "2", troopCount = 2),
                "outsideEnemy" to CountryState(ownerId = "1", troopCount = 20),
                "naMine" to CountryState(ownerId = "0", troopCount = 10),
                "naEight" to CountryState(ownerId = "1", troopCount = 8),
                "naSix" to CountryState(ownerId = "2", troopCount = 6),
                "naFourA" to CountryState(ownerId = "3", troopCount = 4),
                "naFourB" to CountryState(ownerId = "4", troopCount = 4),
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

        val yellowClaims = session.context.continentClaims
            .filter { claim -> claim.playerId == "0" }
            .associateBy(JeffreyContinentClaim::continentId)

        assertEquals(2, yellowClaims.size)
        assertEquals(64, yellowClaims.getValue("africa").strength)
        assertEquals(7, yellowClaims.getValue("africa").troopsToConquer)
        assertEquals(56, yellowClaims.getValue("northAmerica").strength)
        assertEquals(22, yellowClaims.getValue("northAmerica").troopsToConquer)
        assertEquals("africa", session.context.pickedContinentClaim?.continentId)
    }

    @Test
    fun `fortify uses largest external source connected to owned continent country`() {
        val session = fortifySession(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 2),
                "b" to CountryState(ownerId = "0", troopCount = 5),
                "x" to CountryState(ownerId = "0", troopCount = 8),
                "y" to CountryState(ownerId = "0", troopCount = 4),
                "enemy" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to setOf("x", "enemy"),
                "b" to setOf("y"),
                "x" to setOf("a"),
                "y" to setOf("b"),
                "enemy" to setOf("a"),
            ),
            pickedContinentCountryIds = setOf("a", "b", "enemy"),
        )
        val objective = JeffreyContinentObjective(
            JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 6,
                nearbyTroops = 0,
                strength = 73,
                isOwned = false,
            )
        )

        assertEquals(65, objective.getPhaseStrength(session))
        val action = objective.createFortifyAction(session, Random(1))

        assertTrue(action is GameAction.FortifyCountry)
        assertEquals("x", action.sourceCountry)
        assertEquals("a", action.targetCountry)
        assertEquals(7, action.numberTroops)
    }

    @Test
    fun `fortify uses internal source and weakest adjacent enemy when no external source exists`() {
        val session = fortifySession(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 4),
                "b" to CountryState(ownerId = "0", troopCount = 7),
                "c" to CountryState(ownerId = "0", troopCount = 2),
                "enemyWeak" to CountryState(ownerId = "1", troopCount = 1),
                "enemyStrong" to CountryState(ownerId = "1", troopCount = 5),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to setOf("b", "enemyWeak"),
                "b" to setOf("a", "c"),
                "c" to setOf("b", "enemyStrong"),
                "enemyWeak" to setOf("a"),
                "enemyStrong" to setOf("c"),
            ),
            pickedContinentCountryIds = setOf("a", "b", "c", "enemyWeak", "enemyStrong"),
        )
        val objective = JeffreyContinentObjective(
            JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 13,
                nearbyTroops = 0,
                strength = 73,
                isOwned = false,
            )
        )

        assertEquals(65, objective.getPhaseStrength(session))
        val action = objective.createFortifyAction(session, Random(1))

        assertTrue(action is GameAction.FortifyCountry)
        assertEquals("b", action.sourceCountry)
        assertEquals("a", action.targetCountry)
        assertEquals(6, action.numberTroops)
    }

    private fun testJeffreySession(): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
            ),
        )

    private fun fortifySession(
        countries: Map<String, CountryState>,
        adjacentCountryIdsByCountry: Map<String, Set<String>>,
        pickedContinentCountryIds: Set<String>,
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Fortify,
                nextActionIndex = 7,
                countryStates = countries.toMutableMap(),
                adjacentCountryIdsByCountry = adjacentCountryIdsByCountry.toMutableMap(),
                pickedContinentCountryIds = pickedContinentCountryIds,
            ),
        )

    private fun continentGameState(
        countries: Map<String, CountryState>,
        players: List<PlayerState> = listOf(
            PlayerState(id = "0", colorPaletteIndex = 0),
            PlayerState(id = "1", colorPaletteIndex = 1),
            PlayerState(id = "2", colorPaletteIndex = 2),
        ),
    ): GameState =
        GameState(
            players = players,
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
