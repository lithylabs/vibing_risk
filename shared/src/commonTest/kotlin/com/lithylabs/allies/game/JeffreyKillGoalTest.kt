package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*
import kotlin.test.*

class JeffreyKillGoalTest {
    @Test
    fun `creates kill forest when all target countries are reachable and affordable`() {
        val session = testJeffreySession()
        val mapConfig = killPathMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 22),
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

        val candidate = session.context.pickedKillCandidate

        assertNotNull(candidate)
        assertEquals("1", candidate.killedPlayerId)
        assertEquals(setOf("b", "c"), candidate.coveredCountryIds)
        assertEquals(5, candidate.totalCost)
        assertEquals(15, candidate.buffer)
        assertEquals(listOf("a"), candidate.rootPlans.map(JeffreyKillRootPlan::rootCountryId))
        assertEquals(listOf("b", "c"), candidate.forest.executionTargets().map { target -> target.countryId })
    }

    @Test
    fun `uses jeffrey owned countries as separate kill forest roots`() {
        val session = testJeffreySession()
        val mapConfig = blockedByOwnCountryMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 18),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "c" to CountryState(ownerId = "0", troopCount = 18),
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
        assertEquals(setOf("a", "c"), candidate.rootPlans.map(JeffreyKillRootPlan::rootCountryId).toSet())
    }

    @Test
    fun `uses draft resource gain when evaluating root deficits`() {
        val session = testJeffreySession()
        val mapConfig = draftKillPathMapConfig()
        val gameState = killPathGameState(
            playerResources = 2,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 5),
                "b" to CountryState(ownerId = "1", troopCount = 2),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "z" to CountryState(ownerId = "0", troopCount = 20),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        val candidate = session.context.pickedKillCandidate
        assertNotNull(candidate)
        assertEquals(2, candidate.rootPlans.single().draftNeeded)
    }

    @Test
    fun `adds kill card value to remaining troop viability`() {
        val session = testJeffreySession()
        val mapConfig = draftKillPathMapConfig()
        val gameState = killPathGameState(
            aiCards = listOf(
                RiskCard(id = "i", symbol = RiskCardSymbol.Infantry),
                RiskCard(id = "c", symbol = RiskCardSymbol.Cavalry),
            ),
            player1Cards = listOf(
                RiskCard(id = "p1", symbol = RiskCardSymbol.Infantry),
                RiskCard(id = "p2", symbol = RiskCardSymbol.Cavalry),
                RiskCard(id = "p3", symbol = RiskCardSymbol.Artillery),
            ),
            nextCardTradeBonus = 15,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 7),
                "b" to CountryState(ownerId = "1", troopCount = 2),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "z" to CountryState(ownerId = "0", troopCount = 10),
            ),
        )
        analyze(
            session = session,
            gameState = gameState,
            mapConfig = mapConfig,
        )

        val candidate = session.context.pickedKillCandidate
        assertNotNull(candidate)
        assertEquals("a", candidate.rootPlans.single().rootCountryId)
        assertEquals(15, candidate.cardValue)
        assertEquals(25, candidate.remainingTroopsAfterKill)
    }

    @Test
    fun `picks kill candidate split across two roots`() {
        val session = testJeffreySession()
        val mapConfig = splitKillPathMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 18),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "e" to CountryState(ownerId = "2", troopCount = 8),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "0", troopCount = 18),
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
        assertEquals(setOf("a", "d"), candidate.rootPlans.map(JeffreyKillRootPlan::rootCountryId).toSet())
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
    }

    @Test
    fun `skips kill forest when root deficits are unaffordable`() {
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

        assertNull(session.context.pickedKillCandidate)
    }

    @Test
    fun `does not require attacking unrelated countries after kill targets are connected`() {
        val session = testJeffreySession()
        val mapConfig = completedKillWithExtraCountriesMapConfig()
        val gameState = killPathGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 22),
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

        val candidate = session.context.pickedKillCandidate

        assertNotNull(candidate)
        assertEquals(listOf("b", "c"), candidate.forest.executionTargets().map { target -> target.countryId })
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
    }

    @Test
    fun `create objective explains missing kill candidate`() {
        val session = testJeffreySession()
        val objective = JeffreyKillGoal.createObjectives(session).single()

        assertEquals("KillPlayer", objective.commentName)
        assertEquals("no affordable kill forests", objective.statusReason)
        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `kill objective drafts into first root deficit`() {
        val session = testJeffreySession()
        session.context.phase = TurnPhase.Draft
        session.context.draftTroopsRemaining = 2
        val mapConfig = draftKillPathMapConfig()
        val gameState = killPathGameState(
            playerResources = 2,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 5),
                "b" to CountryState(ownerId = "1", troopCount = 2),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "z" to CountryState(ownerId = "0", troopCount = 20),
            ),
        )
        analyze(session, gameState, mapConfig)
        val objective = JeffreyKillGoal.createObjectives(session).single()

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createDraftAction(session, Random(1))

        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("a", action.country)
        assertEquals(2, action.numberTroops)
    }

    @Test
    fun `kill objective attacks cheapest valid forest target`() {
        val session = testJeffreySession()
        session.context.phase = TurnPhase.Attack
        val mapConfig = killPathMapConfig()
        val gameState = killPathGameState(
            phase = TurnPhase.Attack,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 22),
                "b" to CountryState(ownerId = "1", troopCount = 2),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "0", troopCount = 1),
            ),
        )
        analyze(session, gameState, mapConfig)
        val objective = JeffreyKillGoal.createObjectives(session).single()

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createAttackAction(session, Random(1))

        assertTrue(action is GameAction.AttackCountry)
        assertEquals("a", action.attackerCountry)
        assertEquals("b", action.defenderCountry)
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
        player1Cards: List<RiskCard> = emptyList(),
        phase: TurnPhase = TurnPhase.Draft,
        playerResources: Int = 0,
        playerResourceGain: Int = 0,
        nextCardTradeBonus: Int = 4,
    ): GameState =
        GameState(
            players = listOf(
                PlayerState(id = "0", colorPaletteIndex = 0, cards = aiCards),
                PlayerState(id = "1", colorPaletteIndex = 1, cards = player1Cards),
                PlayerState(id = "2", colorPaletteIndex = 2),
            ),
            map = countries,
            turnIndex = 0,
            roundNumber = 1,
            currentPlayerId = "0",
            phase = phase,
            playerResources = playerResources,
            playerResourceGain = playerResourceGain,
            nextCardTradeBonus = nextCardTradeBonus,
        )

    private fun draftKillPathMapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "a", name = "A", path = "", connectedCountries = listOf("b")),
                MapCountryConfig(id = "b", name = "B", path = "", connectedCountries = listOf("a", "c")),
                MapCountryConfig(id = "c", name = "C", path = "", connectedCountries = listOf("b")),
                MapCountryConfig(id = "z", name = "Z", path = "", connectedCountries = emptyList()),
            ),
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
