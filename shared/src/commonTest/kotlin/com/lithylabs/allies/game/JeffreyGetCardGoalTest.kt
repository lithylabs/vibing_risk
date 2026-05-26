package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*
import kotlin.test.*

class JeffreyGetCardGoalTest {
    @Test
    fun `prefers target that needs no draft before one troop defender that needs draft`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 3, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 6, defenderTroops = 2),
            ),
        )

        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyGetCardObjective)
        val action = objective.createAttackAction(session, Random(1))
        assertTrue(action is GameAction.AttackCountry)
        assertEquals("c", action.attackerCountry)
        assertEquals("d", action.defenderCountry)
    }

    @Test
    fun `get card drafts all remaining troops to improve the best attackable target`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            pickedContinentCountryIds = setOf("d"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 4, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 3, defenderTroops = 1),
            ),
        )

        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyGetCardObjective)
        val action = objective.createDraftAction(session, Random(1))
        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("a", action.country)
        assertEquals(1, action.numberTroops)
        assertEquals("a -> b", objective.commentDecision(session))
    }

    @Test
    fun `prefers highest probability target even when lower troop target exists`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            pickedContinentCountryIds = setOf("d"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 3, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 8, defenderTroops = 2),
            ),
        )

        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyGetCardObjective)
        val action = objective.createAttackAction(session, Random(1))
        assertTrue(action is GameAction.AttackCountry)
        assertEquals("c", action.attackerCountry)
        assertEquals("d", action.defenderCountry)
    }

    @Test
    fun `draft action places all remaining troops for selected target`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 3,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 2, defenderTroops = 1),
            ),
        )

        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyGetCardObjective)
        val action = objective.createDraftAction(session, Random(1))
        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("a", action.country)
        assertEquals(3, action.numberTroops)
        assertEquals("0", action.playerId)
    }

    @Test
    fun `get card does not draft after another objective already drafted`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 3, defenderTroops = 1),
            ),
        )
        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertEquals(
            AiObjectiveStatus.Success,
            objective.processLastMove(
                session = session,
                lastAction = GameAction.AdjustDraftTroops(
                    actionIndex = 7,
                    country = "a",
                    numberTroops = 1,
                    playerId = "0",
                ),
                objectives = emptyList(),
            ),
        )
        assertEquals("higher priority draft already spent", objective.statusReason)
    }

    @Test
    fun `creates inactive draft objective when target needs more troops than available`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 2, defenderTroops = 2),
            ),
        )

        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertEquals("GetCard", objective.commentName)
        assertEquals("no card attack can reach required odds", objective.commentReason(session))
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `attack objective is not selectable below fifty percent odds`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 2, defenderTroops = 2),
            ),
        )
        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertNull(objective.createAttackAction(session, Random(1)))
    }

    @Test
    fun `get card tries next attack after failed attack`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 4, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 4, defenderTroops = 1),
            ),
        )
        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyGetCardObjective)
        val firstAction = objective.createAttackAction(session, Random(1))
        assertTrue(firstAction is GameAction.AttackCountry)
        assertEquals("a", firstAction.attackerCountry)
        assertEquals("b", firstAction.defenderCountry)

        objective.status = objective.processLastMove(
            session = session,
            lastAction = firstAction.copy(conquered = false),
            objectives = emptyList(),
        )

        val nextAction = objective.createAttackAction(session, Random(1))
        assertTrue(nextAction is GameAction.AttackCountry)
        assertEquals("c", nextAction.attackerCountry)
        assertEquals("d", nextAction.defenderCountry)
    }

    @Test
    fun `analyze stores desired fortify when no card attack can reach odds this turn`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(
                legalAttack("a", "enemy", attackerTroops = 2, defenderTroops = 3),
            ),
            countryStates = mutableMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 2),
                "source" to CountryState(ownerId = "0", troopCount = 6),
                "enemy" to CountryState(ownerId = "1", troopCount = 3),
            ),
            adjacentCountryIdsByCountry = mutableMapOf(
                "a" to setOf("source", "enemy"),
                "source" to setOf("a"),
                "enemy" to setOf("a"),
            ),
        )

        JeffreyGetCardGoal.analyze(
            session = session,
            gameState = testGameState(),
            action = null,
            mapConfig = testMapConfig(),
        )

        val desiredFortify = session.context.desiredFortify
        assertNotNull(desiredFortify)
        assertEquals("source", desiredFortify.sourceCountryId)
        assertEquals("a", desiredFortify.targetCountryId)
        assertTrue(desiredFortify.desiredTroops > 0)
    }

    private fun testSession(
        phase: TurnPhase,
        draftTroopsRemaining: Int = 0,
        pickedContinentCountryIds: Set<String> = emptySet(),
        legalAttacks: MutableList<AiLegalAttack>,
        countryStates: MutableMap<String, CountryState> = mutableMapOf(),
        adjacentCountryIdsByCountry: MutableMap<String, Set<String>> = mutableMapOf(),
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = phase,
                nextActionIndex = 7,
                draftTroopsRemaining = draftTroopsRemaining,
                legalAttacks = legalAttacks,
                pickedContinentCountryIds = pickedContinentCountryIds,
                countryStates = countryStates,
                adjacentCountryIdsByCountry = adjacentCountryIdsByCountry,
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
}
