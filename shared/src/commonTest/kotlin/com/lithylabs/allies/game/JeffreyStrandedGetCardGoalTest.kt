package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*
import kotlin.test.*

class JeffreyStrandedGetCardGoalTest {
    @Test
    fun `analyzes all stranded no draft card targets`() {
        val session = testSession()
        session.context.legalAttacks += listOf(
            legalAttack("strandedA", "one", attackerTroops = 3, defenderTroops = 1),
            legalAttack("strandedB", "two", attackerTroops = 4, defenderTroops = 2),
            legalAttack("network", "ignored", attackerTroops = 10, defenderTroops = 1),
        )

        JeffreyStrandedGetCardGoal.analyze(
            session = session,
            gameState = gameState(),
            action = null,
            mapConfig = mapConfig(),
        )

        assertEquals(
            listOf("strandedA" to "one", "strandedB" to "two"),
            session.context.strandedGetCardTargets.map { target -> target.attackerCountry to target.defenderCountry },
        )
    }

    @Test
    fun `failed stranded attack is removed and next target can be tried`() {
        val session = testSession(
            strandedTargets = mutableListOf(
                strandedTarget("strandedA", "one", attackerTroops = 3, defenderTroops = 1),
                strandedTarget("strandedB", "two", attackerTroops = 4, defenderTroops = 2),
            ),
            legalAttacks = mutableListOf(
                legalAttack("strandedA", "one", attackerTroops = 3, defenderTroops = 1),
                legalAttack("strandedB", "two", attackerTroops = 4, defenderTroops = 2),
            ),
        )
        val objective = JeffreyStrandedGetCardObjective(noTargetReason = "none")

        val status = objective.processLastMove(
            session = session,
            lastAction = GameAction.AttackCountry(
                actionIndex = 7,
                attackerCountry = "strandedA",
                defenderCountry = "one",
                conquered = false,
                playerId = "0",
            ),
            objectives = emptyList(),
        )

        assertEquals(AiObjectiveStatus.Active, status)
        assertEquals(setOf("strandedA->one"), session.context.failedStrandedGetCardTargetKeys)
        val action = objective.createAttackAction(session, Random(1))
        assertTrue(action is GameAction.AttackCountry)
        assertEquals("strandedB", action.attackerCountry)
        assertEquals("two", action.defenderCountry)
    }

    @Test
    fun `failed stranded attack does not stay active when remaining targets are unavailable`() {
        val session = testSession(
            strandedTargets = mutableListOf(
                strandedTarget("strandedA", "one", attackerTroops = 3, defenderTroops = 1),
                strandedTarget("strandedB", "two", attackerTroops = 4, defenderTroops = 2),
            ),
            legalAttacks = mutableListOf(
                legalAttack("strandedA", "one", attackerTroops = 3, defenderTroops = 1),
            ),
        )
        val objective = JeffreyStrandedGetCardObjective(noTargetReason = "none")

        val status = objective.processLastMove(
            session = session,
            lastAction = GameAction.AttackCountry(
                actionIndex = 7,
                attackerCountry = "strandedA",
                defenderCountry = "one",
                conquered = false,
                playerId = "0",
            ),
            objectives = emptyList(),
        )

        assertEquals(AiObjectiveStatus.NoAction, status)
        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `analyzer filters current failed stranded attack so capture can resume same turn`() {
        val session = testSession()
        session.context.legalAttacks += legalAttack("strandedA", "one", attackerTroops = 3, defenderTroops = 1)

        JeffreyStrandedGetCardGoal.analyze(
            session = session,
            gameState = gameState(),
            action = GameAction.AttackCountry(
                actionIndex = 7,
                attackerCountry = "strandedA",
                defenderCountry = "one",
                conquered = false,
                playerId = "0",
            ),
            mapConfig = mapConfig(),
        )

        assertTrue(session.context.strandedGetCardTargets.isEmpty())
    }

    @Test
    fun `continent capture yields on three troop target while stranded target remains`() {
        val session = captureSession(
            strandedTargets = mutableListOf(
                strandedTarget("strandedA", "one", attackerTroops = 3, defenderTroops = 1),
            )
        )
        val objective = JeffreyContinentCaptureObjective(
            plan = capturePlan(),
            unavailableReason = "none",
        )

        assertEquals(AiObjectiveStatus.NoAction, objective.processLastMove(session, null, emptyList()))
        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `continent capture attacks three troop target after stranded targets are gone`() {
        val session = captureSession(strandedTargets = mutableListOf())
        val objective = JeffreyContinentCaptureObjective(
            plan = capturePlan(),
            unavailableReason = "none",
        )

        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(session, null, emptyList()))
        val action = objective.createAttackAction(session, Random(1))

        assertTrue(action is GameAction.AttackCountry)
        assertEquals("a", action.attackerCountry)
        assertEquals("b", action.defenderCountry)
    }

    private fun testSession(
        strandedTargets: MutableList<JeffreyStrandedGetCardTarget> = mutableListOf(),
        legalAttacks: MutableList<AiLegalAttack> = mutableListOf(),
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Attack,
                nextActionIndex = 8,
                legalAttacks = legalAttacks,
                pickedContinentCountryIds = setOf("inside", "target"),
                strandedGetCardTargets = strandedTargets,
            ),
        )

    private fun captureSession(
        strandedTargets: MutableList<JeffreyStrandedGetCardTarget>,
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = TurnPhase.Attack,
                nextActionIndex = 8,
                countryStates = mutableMapOf(
                    "a" to CountryState(ownerId = "0", troopCount = 20),
                    "b" to CountryState(ownerId = "1", troopCount = 3),
                ),
                adjacentCountryIdsByCountry = mutableMapOf(
                    "a" to setOf("b"),
                    "b" to setOf("a"),
                ),
                strandedGetCardTargets = strandedTargets,
            ),
        )

    private fun capturePlan(): JeffreyContinentCapturePlan =
        JeffreyContinentCapturePlan(
            continentId = "north",
            allContinentCountryIds = setOf("a", "b"),
            ownedContinentCountryIds = setOf("a"),
            unownedContinentCountryIds = setOf("b"),
            rootCountryIds = setOf("a"),
            forest = AttackForest(
                roots = listOf(
                    AttackTarget(
                        countryId = "a",
                        attackCountryId = null,
                        ownerId = "0",
                        troops = 0,
                        cost = 0,
                        targets = listOf(
                            AttackTarget(
                                countryId = "b",
                                attackCountryId = "a",
                                ownerId = "1",
                                troops = 3,
                                cost = 4,
                            )
                        ),
                    )
                )
            ),
            startOwnedContinentTroops = 20,
        )

    private fun gameState(): GameState =
        GameState(
            players = listOf(
                PlayerState(id = "0", colorPaletteIndex = 0),
                PlayerState(id = "1", colorPaletteIndex = 1),
            ),
            map = mapOf(
                "inside" to CountryState(ownerId = "0", troopCount = 5),
                "network" to CountryState(ownerId = "0", troopCount = 10),
                "target" to CountryState(ownerId = "1", troopCount = 3),
                "strandedA" to CountryState(ownerId = "0", troopCount = 3),
                "strandedB" to CountryState(ownerId = "0", troopCount = 4),
                "one" to CountryState(ownerId = "1", troopCount = 1),
                "two" to CountryState(ownerId = "1", troopCount = 2),
                "ignored" to CountryState(ownerId = "1", troopCount = 1),
            ),
            turnIndex = 0,
            roundNumber = 1,
            phase = TurnPhase.Attack,
            currentPlayerId = "0",
            playerResources = 0,
            playerResourceGain = 0,
        )

    private fun mapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "inside", name = "Inside", path = "", connectedCountries = listOf("network", "target")),
                MapCountryConfig(id = "network", name = "Network", path = "", connectedCountries = listOf("inside", "ignored")),
                MapCountryConfig(id = "target", name = "Target", path = "", connectedCountries = listOf("inside")),
                MapCountryConfig(id = "strandedA", name = "Stranded A", path = "", connectedCountries = listOf("one")),
                MapCountryConfig(id = "strandedB", name = "Stranded B", path = "", connectedCountries = listOf("two")),
                MapCountryConfig(id = "one", name = "One", path = "", connectedCountries = listOf("strandedA")),
                MapCountryConfig(id = "two", name = "Two", path = "", connectedCountries = listOf("strandedB")),
                MapCountryConfig(id = "ignored", name = "Ignored", path = "", connectedCountries = listOf("network")),
            ),
        )

    private fun legalAttack(
        attackerCountry: String,
        defenderCountry: String,
        attackerTroops: Int,
        defenderTroops: Int,
    ): AiLegalAttack =
        AiLegalAttack(
            attackerCountry = attackerCountry,
            defenderCountry = defenderCountry,
            attackerTroops = attackerTroops,
            defenderTroops = defenderTroops,
            defenderPlayerId = "1",
        )

    private fun strandedTarget(
        attackerCountry: String,
        defenderCountry: String,
        attackerTroops: Int,
        defenderTroops: Int,
    ): JeffreyStrandedGetCardTarget =
        JeffreyStrandedGetCardTarget(
            attackerCountry = attackerCountry,
            defenderCountry = defenderCountry,
            attackerTroops = attackerTroops,
            defenderTroops = defenderTroops,
        )
}
