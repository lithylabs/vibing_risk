package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*
import kotlin.test.*

class JeffreyKillGoalTest {
    @Test
    fun `creates kill paths until cheapest path kills target player`() {
        val session = testJeffreySession()
        val mapConfig = killPathMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 12),
                "b" to CountryState(ownerId = "1", troopCount = 2),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "0", troopCount = 1),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        val targetKillPaths = session.context.allKillPaths()
            .filter { path -> "1" in path.killedPlayerIds }

        assertEquals(5, targetKillPaths.minOf { path -> path.totalCost })
        assertTrue("a" in session.context.killPathsByStartCountry)
        assertTrue(
            session.context.allKillPaths().any { path ->
                "1" in path.killedPlayerIds &&
                    path.attackedCountries.map { attackedCountry -> attackedCountry.countryId } == listOf("b", "c") &&
                    path.attackedCountries.map { attackedCountry -> attackedCountry.aggregateCost } == listOf(3, 5) &&
                    path.attackedCountries.last().killedPlayerId == "1"
            }
        )
        assertEquals(5, session.context.pickedKillPath?.totalCost)
        assertEquals("1", session.context.pickedKillCandidate?.killedPlayerId)
        assertEquals(5, session.context.pickedKillCandidate?.totalCost)
        assertEquals(1, session.context.pickedKillCandidate?.paths?.size)
    }

    @Test
    fun `uses jeffrey owned countries as separate kill path sources`() {
        val session = testJeffreySession()
        val mapConfig = blockedByOwnCountryMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 12),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "c" to CountryState(ownerId = "0", troopCount = 8),
                "d" to CountryState(ownerId = "1", troopCount = 1),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        val candidate = session.context.pickedKillCandidate
        assertNotNull(candidate)
        assertEquals("1", candidate.killedPlayerId)
        assertEquals(setOf("b", "d"), candidate.coveredCountryIds)
        assertTrue(candidate.paths.any { path -> path.startCountryId == "c" })
    }

    @Test
    fun `uses draft resource gain when evaluating start country budget`() {
        val session = testJeffreySession()
        val mapConfig = killPathMapConfig()
        val gameState = killPathGameState(
            playerResourceGain = 12,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 1),
                "b" to CountryState(ownerId = "1", troopCount = 2),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "0", troopCount = 1),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        assertEquals(
            setOf("b", "c"),
            session.context.allKillPaths()
                .flatMap(JeffreyKillPath::attackedCountries)
                .map(AttackedCountry::countryId)
                .filterTo(mutableSetOf()) { countryId -> countryId in setOf("b", "c") },
        )
    }

    @Test
    fun `picks cheapest kill path using resource gain with cards`() {
        val session = testJeffreySession()
        val mapConfig = killPathMapConfig()
        val gameState = killPathGameState(
            aiCards = listOf(
                RiskCard(id = "i", symbol = RiskCardSymbol.Infantry),
                RiskCard(id = "c", symbol = RiskCardSymbol.Cavalry),
                RiskCard(id = "a", symbol = RiskCardSymbol.Artillery),
            ),
            playerResourceGain = 3,
            nextCardTradeBonus = 4,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 8),
                "b" to CountryState(ownerId = "1", troopCount = 2),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "0", troopCount = 1),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        assertEquals(5, session.context.pickedKillPath?.totalCost)
        assertEquals("a", session.context.pickedKillPath?.startCountryId)
    }

    @Test
    fun `picks kill candidate split across two paths`() {
        val session = testJeffreySession()
        val mapConfig = splitKillPathMapConfig()
        val gameState = killPathGameState(
            playerResourceGain = 8,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 6),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "e" to CountryState(ownerId = "2", troopCount = 8),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "0", troopCount = 6),
            ),
        )

        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        val candidate = session.context.pickedKillCandidate
        assertNotNull(candidate)
        assertEquals("1", candidate.killedPlayerId)
        assertEquals(setOf("b", "c"), candidate.coveredCountryIds)
        assertEquals(2, candidate.paths.size)
        assertEquals(setOf("a", "d"), candidate.paths.map(JeffreyKillPath::startCountryId).toSet())
        assertNull(session.context.pickedKillPath)
    }

    @Test
    fun `rejects two path kill candidate when resources cannot cover start deficits`() {
        val session = testJeffreySession()
        val mapConfig = splitKillPathMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 1),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "e" to CountryState(ownerId = "2", troopCount = 8),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "0", troopCount = 1),
            ),
        )

        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        assertNull(session.context.pickedKillCandidate)
        assertNull(session.context.pickedKillPath)
    }

    @Test
    fun `skips kill path creation when optimistic resource bound is unaffordable`() {
        val session = testJeffreySession()
        val mapConfig = killPathMapConfig()
        val gameState = killPathGameState(
            playerResourceGain = 3,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 1),
                "b" to CountryState(ownerId = "1", troopCount = 20),
                "c" to CountryState(ownerId = "1", troopCount = 20),
                "d" to CountryState(ownerId = "0", troopCount = 1),
            ),
        )

        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        assertTrue(session.context.killPathsByStartCountry.isEmpty())
        assertNull(session.context.pickedKillCandidate)
        assertNull(session.context.pickedKillPath)
    }

    @Test
    fun `does not expand completed kill paths through unrelated countries`() {
        val session = testJeffreySession()
        val mapConfig = completedKillWithExtraCountriesMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 10),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "2", troopCount = 1),
                "e" to CountryState(ownerId = "2", troopCount = 1),
            ),
        )

        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        val completedKillPaths = session.context.allKillPaths()
            .filter { path -> "1" in path.killedPlayerIds }

        assertTrue(completedKillPaths.isNotEmpty())
        assertTrue(
            completedKillPaths.all { path ->
                path.attackedCountries.map(AttackedCountry::countryId).toSet() == setOf("b", "c")
            }
        )
    }

    @Test
    fun `does not create kill candidate when target is behind unaffordable blockers`() {
        val session = testJeffreySession()
        val mapConfig = blockedTargetMapConfig()
        val gameState = killPathGameState(
            playerResourceGain = 8,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 10),
                "b" to CountryState(ownerId = "2", troopCount = 1),
                "c" to CountryState(ownerId = "2", troopCount = 1),
                "d" to CountryState(ownerId = "2", troopCount = 1),
                "e" to CountryState(ownerId = "2", troopCount = 1),
                "x" to CountryState(ownerId = "2", troopCount = 40),
                "y" to CountryState(ownerId = "2", troopCount = 40),
                "t" to CountryState(ownerId = "1", troopCount = 1),
            ),
        )

        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        assertNull(session.context.pickedKillCandidate)
        assertNull(session.context.pickedKillPath)
    }

    @Test
    fun `create objective explains missing kill candidate`() {
        val session = testJeffreySession()
        val objective = JeffreyKillGoal.createObjectives(session).single()

        assertEquals("KillPlayer", objective.commentName)
        assertEquals("no affordable kill paths", objective.statusReason)
        assertNull(objective.createAttackAction(session, Random(1)))
    }

    private fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        mapConfig: MapConfig,
    ) {
        val step = GameStep(
            action = GameAction.StartGame(actionIndex = 0, playerId = "0"),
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
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 0,
            ),
        )

    private fun killPathGameState(
        countries: Map<String, CountryState>,
        aiCards: List<RiskCard> = emptyList(),
        playerResourceGain: Int = 0,
        nextCardTradeBonus: Int = 4,
    ): GameState =
        GameState(
            players = listOf(
                PlayerState(id = "0", colorPaletteIndex = 0, cards = aiCards),
                PlayerState(id = "1", colorPaletteIndex = 1),
                PlayerState(id = "2", colorPaletteIndex = 2),
            ),
            map = countries,
            turnIndex = 0,
            roundNumber = 1,
            currentPlayerId = "0",
            phase = TurnPhase.Draft,
            playerResources = 0,
            playerResourceGain = playerResourceGain,
            nextCardTradeBonus = nextCardTradeBonus,
        )

    private fun JeffreyAiContext.allKillPaths(): List<JeffreyKillPath> =
        killPathsByStartCountry.values.flatten()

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

    private fun splitKillPathMapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "a", name = "A", path = "", connectedCountries = listOf("b")),
                MapCountryConfig(id = "b", name = "B", path = "", connectedCountries = listOf("a", "e")),
                MapCountryConfig(id = "e", name = "E", path = "", connectedCountries = listOf("b", "c")),
                MapCountryConfig(id = "c", name = "C", path = "", connectedCountries = listOf("e", "d")),
                MapCountryConfig(id = "d", name = "D", path = "", connectedCountries = listOf("c")),
            ),
        )

    private fun completedKillWithExtraCountriesMapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "a", name = "A", path = "", connectedCountries = listOf("b")),
                MapCountryConfig(id = "b", name = "B", path = "", connectedCountries = listOf("a", "c")),
                MapCountryConfig(id = "c", name = "C", path = "", connectedCountries = listOf("b", "d", "e")),
                MapCountryConfig(id = "d", name = "D", path = "", connectedCountries = listOf("c", "e")),
                MapCountryConfig(id = "e", name = "E", path = "", connectedCountries = listOf("c", "d")),
            ),
        )

    private fun blockedTargetMapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "a", name = "A", path = "", connectedCountries = listOf("b", "c")),
                MapCountryConfig(id = "b", name = "B", path = "", connectedCountries = listOf("a", "d")),
                MapCountryConfig(id = "c", name = "C", path = "", connectedCountries = listOf("a", "e")),
                MapCountryConfig(id = "d", name = "D", path = "", connectedCountries = listOf("b", "x")),
                MapCountryConfig(id = "e", name = "E", path = "", connectedCountries = listOf("c", "y")),
                MapCountryConfig(id = "x", name = "X", path = "", connectedCountries = listOf("d", "t")),
                MapCountryConfig(id = "y", name = "Y", path = "", connectedCountries = listOf("e", "t")),
                MapCountryConfig(id = "t", name = "T", path = "", connectedCountries = listOf("x", "y")),
            ),
        )
}
