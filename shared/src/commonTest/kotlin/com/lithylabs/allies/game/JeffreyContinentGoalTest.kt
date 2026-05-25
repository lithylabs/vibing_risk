package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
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
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentDraftObjective>()
            .single()

        assertEquals("ContinentDraft", objective.commentName)
        assertEquals("no continent claim above 50", objective.statusReason)
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `create objective returns draft objective for picked continent claim`() {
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

        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentDraftObjective>()
            .single()

        assertNotNull(objective)
        assertEquals("ContinentDraft", objective.commentName)
        assertNull(objective.createDraftAction(session, Random(1)))
        assertEquals(
            "selectedContinent=north",
            objective.statusReason,
        )
    }

    @Test
    fun `fortify goal creates fortify objective from existing picked continent claim`() {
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

        val objective = JeffreyFortifyGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyFortifyObjective)
        assertEquals("Fortify", objective.commentName)
        assertEquals(
            "selectedContinent=north, strength=73, insideTroops=8, nearbyTroops=0, strongestOpponentInsideTroops=3, troopsToConquer=6, isOwned=false",
            objective.statusReason,
        )
    }

    @Test
    fun `continent draft places all resources on biggest owned country in picked continent`() {
        val session = draftSession(
            draftTroopsRemaining = 5,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 2),
                "b" to CountryState(ownerId = "0", troopCount = 8),
                "c" to CountryState(ownerId = "1", troopCount = 12),
                "outside" to CountryState(ownerId = "0", troopCount = 20),
            ),
            pickedContinentCountryIds = setOf("a", "b", "c"),
        )
        val objective = JeffreyContinentDraftObjective(
            claim = JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 10,
                nearbyTroops = 0,
                strength = 73,
                isOwned = false,
            )
        )

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createDraftAction(session, Random(1))

        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("b", action.country)
        assertEquals(5, action.numberTroops)
    }

    @Test
    fun `continent draft succeeds when no draft resources remain`() {
        val session = draftSession(
            draftTroopsRemaining = 0,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 2),
            ),
            pickedContinentCountryIds = setOf("a"),
        )
        val objective = JeffreyContinentDraftObjective(
            claim = JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 2,
                nearbyTroops = 0,
                strength = 73,
                isOwned = false,
            )
        )

        assertEquals(AiObjectiveStatus.Success, objective.processLastMove(session, null))
        assertEquals("draft complete", objective.statusReason)
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `continent consolidate drafts into outside source connected through cheap connector`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 4,
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 2),
                "network" to CountryState(ownerId = "0", troopCount = 2),
                "connector" to CountryState(ownerId = "1", troopCount = 2),
                "source" to CountryState(ownerId = "0", troopCount = 4),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to setOf("network"),
                "network" to setOf("inside", "connector"),
                "connector" to setOf("network", "source"),
                "source" to setOf("connector"),
            ),
            pickedContinentCountryIds = setOf("inside"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentConsolidateObjective>()
            .single()

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createDraftAction(session, Random(1))

        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("source", action.country)
        assertEquals(4, action.numberTroops)
    }

    @Test
    fun `continent consolidate attacks committed connector target`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Attack,
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 2),
                "network" to CountryState(ownerId = "0", troopCount = 2),
                "connector" to CountryState(ownerId = "1", troopCount = 2),
                "source" to CountryState(ownerId = "0", troopCount = 8),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to setOf("network"),
                "network" to setOf("inside", "connector"),
                "connector" to setOf("network", "source"),
                "source" to setOf("connector"),
            ),
            pickedContinentCountryIds = setOf("inside"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentConsolidateObjective>()
            .single()

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createAttackAction(session, Random(1))

        assertTrue(action is GameAction.AttackCountry)
        assertEquals("source", action.attackerCountry)
        assertEquals("connector", action.defenderCountry)
    }

    @Test
    fun `continent consolidate prioritizes largest outside source before cheapest connector`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 3,
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 2),
                "bigSource" to CountryState(ownerId = "0", troopCount = 5),
                "bigConnector" to CountryState(ownerId = "1", troopCount = 3),
                "smallSource" to CountryState(ownerId = "0", troopCount = 4),
                "smallConnector" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to setOf("bigConnector", "smallConnector"),
                "bigConnector" to setOf("inside", "bigSource"),
                "bigSource" to setOf("bigConnector"),
                "smallConnector" to setOf("inside", "smallSource"),
                "smallSource" to setOf("smallConnector"),
            ),
            pickedContinentCountryIds = setOf("inside"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentConsolidateObjective>()
            .single()
        val action = objective.createDraftAction(session, Random(1))

        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("bigSource", action.country)
    }

    @Test
    fun `continent consolidate requires five source troops for three troop connector`() {
        val weakSession = continentCaptureSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 3,
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 2),
                "connector" to CountryState(ownerId = "1", troopCount = 3),
                "source" to CountryState(ownerId = "0", troopCount = 4),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to setOf("connector"),
                "connector" to setOf("inside", "source"),
                "source" to setOf("connector"),
            ),
            pickedContinentCountryIds = setOf("inside"),
        )
        val strongSession = continentCaptureSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 3,
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 2),
                "connector" to CountryState(ownerId = "1", troopCount = 3),
                "source" to CountryState(ownerId = "0", troopCount = 5),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to setOf("connector"),
                "connector" to setOf("inside", "source"),
                "source" to setOf("connector"),
            ),
            pickedContinentCountryIds = setOf("inside"),
        )
        val weakObjective = JeffreyContinentGoal.createObjectives(weakSession)
            .filterIsInstance<JeffreyContinentConsolidateObjective>()
            .single()
        val strongObjective = JeffreyContinentGoal.createObjectives(strongSession)
            .filterIsInstance<JeffreyContinentConsolidateObjective>()
            .single()

        assertEquals(AiObjectiveStatus.NoAction, weakObjective.processLastMove(weakSession, null))
        assertNull(weakObjective.createDraftAction(weakSession, Random(1)))
        assertEquals(AiObjectiveStatus.Active, strongObjective.processLastMove(strongSession, null))
        assertNotNull(strongObjective.createDraftAction(strongSession, Random(1)))
    }

    @Test
    fun `continent draft has no action when jeffrey owns no country in picked continent`() {
        val session = draftSession(
            draftTroopsRemaining = 3,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "1", troopCount = 2),
                "b" to CountryState(ownerId = "2", troopCount = 8),
            ),
            pickedContinentCountryIds = setOf("a", "b"),
        )
        val objective = JeffreyContinentDraftObjective(
            claim = JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 0,
                nearbyTroops = 10,
                strength = 51,
                isOwned = false,
            )
        )

        assertEquals(AiObjectiveStatus.NoAction, objective.processLastMove(session, null))
        assertEquals("no owned country in selected continent", objective.statusReason)
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `continent capture drafts only when draft makes cheapest attack reach probability`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 2,
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 12),
                "source" to CountryState(ownerId = "0", troopCount = 3),
                "target" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to emptySet(),
                "source" to setOf("target"),
                "target" to setOf("source"),
            ),
            pickedContinentCountryIds = setOf("inside", "target"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentCaptureObjective>()
            .single()

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createDraftAction(session, Random(1))

        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("source", action.country)
        assertEquals(2, action.numberTroops)
    }

    @Test
    fun `continent capture attacks cheapest valid forest target`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Attack,
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 12),
                "source" to CountryState(ownerId = "0", troopCount = 5),
                "target" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to emptySet(),
                "source" to setOf("target"),
                "target" to setOf("source"),
            ),
            pickedContinentCountryIds = setOf("inside", "target"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentCaptureObjective>()
            .single()

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createAttackAction(session, Random(1))

        assertTrue(action is GameAction.AttackCountry)
        assertEquals("source", action.attackerCountry)
        assertEquals("target", action.defenderCountry)
    }

    @Test
    fun `continent capture can path through countries outside picked continent`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Attack,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 20),
                "c" to CountryState(ownerId = "1", troopCount = 5),
                "d" to CountryState(ownerId = "2", troopCount = 1),
                "outside" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to setOf("c", "outside"),
                "c" to setOf("a", "d"),
                "d" to setOf("c", "outside"),
                "outside" to setOf("a", "d"),
            ),
            pickedContinentCountryIds = setOf("a", "c", "d"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentCaptureObjective>()
            .single()

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createAttackAction(session, Random(1))

        assertTrue(action is GameAction.AttackCountry)
        assertEquals("a", action.attackerCountry)
        assertEquals("outside", action.defenderCountry)
    }

    @Test
    fun `continent capture can attack one target without complete capture path`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Attack,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 12),
                "c" to CountryState(ownerId = "1", troopCount = 1),
                "d" to CountryState(ownerId = "2", troopCount = 1),
                "outsideBlocker" to CountryState(ownerId = "1", troopCount = 8),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to setOf("c"),
                "c" to setOf("a", "outsideBlocker"),
                "outsideBlocker" to setOf("c", "d"),
                "d" to setOf("outsideBlocker"),
            ),
            pickedContinentCountryIds = setOf("a", "c", "d"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentCaptureObjective>()
            .single()

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null))
        val action = objective.createAttackAction(session, Random(1))

        assertTrue(action is GameAction.AttackCountry)
        assertEquals("a", action.attackerCountry)
        assertEquals("c", action.defenderCountry)
    }

    @Test
    fun `continent capture waits when next country does not have probability`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Attack,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 12),
                "source" to CountryState(ownerId = "0", troopCount = 2),
                "c" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to emptySet(),
                "source" to setOf("c"),
                "c" to setOf("source"),
            ),
            pickedContinentCountryIds = setOf("a", "c"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentCaptureObjective>()
            .single()

        assertEquals(AiObjectiveStatus.NoAction, objective.processLastMove(session, null))
        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `continent capture waits when continent cushion is too low`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Attack,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 10),
                "source" to CountryState(ownerId = "0", troopCount = 8),
                "c" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to emptySet(),
                "source" to setOf("c"),
                "c" to setOf("source"),
            ),
            pickedContinentCountryIds = setOf("a", "c"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentCaptureObjective>()
            .single()

        assertEquals(AiObjectiveStatus.NoAction, objective.processLastMove(session, null))
        assertEquals("no valid continent capture attack", objective.statusReason)
        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `continent capture is no action below cushion even when plan exists`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Attack,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 5),
                "b" to CountryState(ownerId = "0", troopCount = 3),
                "c" to CountryState(ownerId = "1", troopCount = 2),
                "d" to CountryState(ownerId = "2", troopCount = 2),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to setOf("c"),
                "b" to setOf("d"),
                "c" to setOf("a", "d"),
                "d" to setOf("b", "c"),
            ),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentCaptureObjective>()
            .single()

        assertEquals(AiObjectiveStatus.NoAction, objective.processLastMove(session, null))
        assertEquals("no valid continent capture attack", objective.statusReason)
    }

    @Test
    fun `continent capture skips draft when cheapest attack already has probability`() {
        val session = continentCaptureSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 3,
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 12),
                "source" to CountryState(ownerId = "0", troopCount = 5),
                "target" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to emptySet(),
                "source" to setOf("target"),
                "target" to setOf("source"),
            ),
            pickedContinentCountryIds = setOf("inside", "target"),
        )
        val objective = JeffreyContinentGoal.createObjectives(session)
            .filterIsInstance<JeffreyContinentCaptureObjective>()
            .single()

        assertEquals(AiObjectiveStatus.Success, objective.processLastMove(session, null))
        assertEquals("capture does not need draft", objective.statusReason)
        assertNull(objective.createDraftAction(session, Random(1)))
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
        val objective = JeffreyFortifyObjective(
            JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 6,
                nearbyTroops = 0,
                strength = 73,
                isOwned = false,
            )
        )

        val action = objective.createFortifyAction(session, Random(1))

        assertTrue(action is GameAction.FortifyCountry)
        assertEquals("x", action.sourceCountry)
        assertEquals("a", action.targetCountry)
        assertEquals(7, action.numberTroops)
    }

    @Test
    fun `fortify merges disconnected external troops when no source connects to continent network`() {
        val session = fortifySession(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 4),
                "target" to CountryState(ownerId = "1", troopCount = 1),
                "x" to CountryState(ownerId = "0", troopCount = 7),
                "y" to CountryState(ownerId = "0", troopCount = 2),
                "z" to CountryState(ownerId = "0", troopCount = 5),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to setOf("target"),
                "target" to setOf("a"),
                "x" to setOf("y"),
                "y" to setOf("x", "z"),
                "z" to setOf("y"),
            ),
            pickedContinentCountryIds = setOf("a", "target"),
        )
        val objective = JeffreyFortifyObjective(
            JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 4,
                nearbyTroops = 0,
                strength = 73,
                isOwned = false,
            )
        )

        val action = objective.createFortifyAction(session, Random(1))

        assertTrue(action is GameAction.FortifyCountry)
        assertEquals("x", action.sourceCountry)
        assertEquals("y", action.targetCountry)
        assertEquals(6, action.numberTroops)
    }

    @Test
    fun `fortify moves second largest stack into largest when largest is beside weakest target`() {
        val session = fortifySession(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 9),
                "b" to CountryState(ownerId = "0", troopCount = 5),
                "weak" to CountryState(ownerId = "1", troopCount = 1),
                "strong" to CountryState(ownerId = "1", troopCount = 4),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to setOf("b", "weak"),
                "b" to setOf("a"),
                "weak" to setOf("a"),
                "strong" to emptySet(),
            ),
            pickedContinentCountryIds = setOf("a", "weak", "strong"),
        )
        val objective = JeffreyFortifyObjective(
            JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 9,
                nearbyTroops = 0,
                strength = 73,
                isOwned = false,
            )
        )

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null, emptyList()))
        val action = objective.createFortifyAction(session, Random(1))

        assertTrue(action is GameAction.FortifyCountry)
        assertEquals("b", action.sourceCountry)
        assertEquals("a", action.targetCountry)
        assertEquals(4, action.numberTroops)
    }

    @Test
    fun `captured continent fortifies largest internal stack to weakest border`() {
        val session = fortifySession(
            countries = linkedMapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 9),
                "borderWeak" to CountryState(ownerId = "0", troopCount = 2),
                "borderStrong" to CountryState(ownerId = "0", troopCount = 6),
                "enemyWeak" to CountryState(ownerId = "1", troopCount = 1),
                "enemyStrong" to CountryState(ownerId = "1", troopCount = 5),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "inside" to setOf("borderWeak", "borderStrong"),
                "borderWeak" to setOf("inside", "enemyWeak"),
                "borderStrong" to setOf("inside", "enemyStrong"),
                "enemyWeak" to setOf("borderWeak"),
                "enemyStrong" to setOf("borderStrong"),
            ),
            pickedContinentCountryIds = setOf("inside", "borderWeak", "borderStrong"),
        )
        val objective = JeffreyFortifyObjective(
            JeffreyContinentClaim(
                continentId = "north",
                playerId = "0",
                insideTroops = 17,
                nearbyTroops = 0,
                strength = 100,
                isOwned = true,
            )
        )

        val action = objective.createFortifyAction(session, Random(1))

        assertTrue(action is GameAction.FortifyCountry)
        assertEquals("inside", action.sourceCountry)
        assertEquals("borderWeak", action.targetCountry)
        assertEquals(8, action.numberTroops)
    }

    @Test
    fun `fortify succeeds without fallback when no continent move exists`() {
        val session = fortifySession(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 5),
                "b" to CountryState(ownerId = "0", troopCount = 1),
                "c" to CountryState(ownerId = "0", troopCount = 5),
                "enemy" to CountryState(ownerId = "1", troopCount = 1),
            ),
            adjacentCountryIdsByCountry = mapOf(
                "a" to setOf("b"),
                "b" to setOf("a"),
                "c" to setOf("enemy"),
                "enemy" to setOf("c"),
            ),
            pickedContinentCountryIds = emptySet(),
        )
        val objective = JeffreyFortifyObjective(claim = null)

        assertEquals(AiObjectiveStatus.Success, objective.processLastMove(session, null, emptyList()))
        assertNull(objective.createFortifyAction(session, Random(1)))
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

    private fun draftSession(
        draftTroopsRemaining: Int,
        countries: Map<String, CountryState>,
        pickedContinentCountryIds: Set<String>,
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 7,
                draftTroopsRemaining = draftTroopsRemaining,
                countryStates = countries.toMutableMap(),
                pickedContinentCountryIds = pickedContinentCountryIds,
            ),
        )

    private fun continentCaptureSession(
        phase: TurnPhase,
        countries: Map<String, CountryState>,
        adjacentCountryIdsByCountry: Map<String, Set<String>>,
        draftTroopsRemaining: Int = 0,
        cardResourceGain: Int = 0,
        pickedContinentCountryIds: Set<String> = countries.keys,
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = phase,
                nextActionIndex = 7,
                draftTroopsRemaining = draftTroopsRemaining,
                cardResourceGain = cardResourceGain,
                countryStates = countries.toMutableMap(),
                adjacentCountryIdsByCountry = adjacentCountryIdsByCountry.toMutableMap(),
                pickedContinentClaim = JeffreyContinentClaim(
                    continentId = "north",
                    playerId = "0",
                    insideTroops = pickedContinentCountryIds
                        .mapNotNull(countries::get)
                        .filter { country -> country.ownerId == "0" }
                        .sumOf(CountryState::troopCount),
                    nearbyTroops = 0,
                    troopsToConquer = pickedContinentCountryIds
                        .mapNotNull(countries::get)
                        .filter { country -> country.ownerId != "0" }
                        .sumOf(CountryState::troopCount),
                    strength = 73,
                    isOwned = false,
                ),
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
