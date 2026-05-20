package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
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
    fun `continent card prefers one troop target inside picked continent before outside target that needs less draft`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            pickedContinentCountryIds = setOf("d"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 4, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 3, defenderTroops = 1),
            ),
        )

        val objective = JeffreyContinentCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyContinentCardObjective)
        val action = objective.createDraftAction(session, Random(1))
        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals("c", action.country)
        assertEquals(1, action.numberTroops)
    }

    @Test
    fun `continent card is success during draft when target already has enough troops`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 5,
            pickedContinentCountryIds = setOf("b"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 4, defenderTroops = 1),
            ),
        )

        val objective = JeffreyContinentCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyContinentCardObjective)
        assertEquals(AiObjectiveStatus.Success, objective.processLastMove(session, null, emptyList()))
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `continent card becomes active during attack after draft success`() {
        val objective = JeffreyContinentCardObjective(
            JeffreyGetCardTarget(
                attackerCountry = "a",
                defenderCountry = "b",
                defenderTroops = 1,
                attackerTroops = 4,
                requiredAttackerTroops = 4,
                isInsidePickedContinent = true,
            )
        )
        val draftSession = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 5,
            pickedContinentCountryIds = setOf("b"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 4, defenderTroops = 1),
            ),
        )
        val attackSession = testSession(
            phase = TurnPhase.Attack,
            pickedContinentCountryIds = setOf("b"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 4, defenderTroops = 1),
            ),
        )

        assertEquals(AiObjectiveStatus.Success, objective.processLastMove(draftSession, null, emptyList()))
        assertEquals(AiObjectiveStatus.Active, objective.processLastMove(attackSession, GameAction.EndDraft(8), emptyList()))
        val action = objective.createAttackAction(attackSession, Random(1))
        assertTrue(action is GameAction.AttackCountry)
        assertEquals("a", action.attackerCountry)
        assertEquals("b", action.defenderCountry)
    }

    @Test
    fun `continent card is no action during draft when no continent target can be drafted`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            pickedContinentCountryIds = setOf("b"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 2, defenderTroops = 2),
            ),
        )

        val objective = JeffreyContinentCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyContinentCardObjective)
        assertEquals(AiObjectiveStatus.NoAction, objective.processLastMove(session, null, emptyList()))
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `get card is success when continent card is active or success`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            pickedContinentCountryIds = setOf("b"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 3, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 3, defenderTroops = 1),
            ),
        )
        val continentCard = JeffreyContinentCardGoal.createObjectives(session).single()
        val getCard = JeffreyGetCardGoal.createObjectives(session).single()

        continentCard.status = continentCard.processLastMove(session, null, listOf(continentCard, getCard))
        getCard.status = getCard.processLastMove(session, null, listOf(continentCard, getCard))

        assertEquals(AiObjectiveStatus.Active, continentCard.status)
        assertEquals(AiObjectiveStatus.Success, getCard.status)
        assertEquals("covered by ContinentCard", getCard.statusReason)

        val readySession = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            pickedContinentCountryIds = setOf("b"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 4, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 3, defenderTroops = 1),
            ),
        )
        val readyContinentCard = JeffreyContinentCardGoal.createObjectives(readySession).single()
        val readyGetCard = JeffreyGetCardGoal.createObjectives(readySession).single()

        readyContinentCard.status = readyContinentCard.processLastMove(readySession, null, listOf(readyContinentCard, readyGetCard))
        readyGetCard.status = readyGetCard.processLastMove(readySession, null, listOf(readyContinentCard, readyGetCard))

        assertEquals(AiObjectiveStatus.Success, readyContinentCard.status)
        assertEquals(AiObjectiveStatus.Success, readyGetCard.status)
        assertEquals("covered by ContinentCard", readyGetCard.statusReason)
    }

    @Test
    fun `get card becomes active when continent card has no action`() {
        val session = testSession(
            phase = TurnPhase.Draft,
            draftTroopsRemaining = 1,
            pickedContinentCountryIds = setOf("b"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 2, defenderTroops = 2),
                legalAttack("c", "d", attackerTroops = 3, defenderTroops = 1),
            ),
        )
        val continentCard = JeffreyContinentCardGoal.createObjectives(session).single()
        val getCard = JeffreyGetCardGoal.createObjectives(session).single()

        continentCard.status = continentCard.processLastMove(session, null, listOf(continentCard, getCard))
        getCard.status = getCard.processLastMove(session, null, listOf(continentCard, getCard))

        assertEquals(AiObjectiveStatus.NoAction, continentCard.status)
        assertEquals(AiObjectiveStatus.Active, getCard.status)
    }

    @Test
    fun `get card prefers target that needs less draft instead of knowing about continent`() {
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
        assertEquals(AiObjectiveStatus.Success, objective.processLastMove(session, null, emptyList()))
        assertEquals("card target already ready to attack", objective.statusReason)
        val action = objective.createDraftAction(session, Random(1))
        assertNull(action)
        assertEquals("a -> b", objective.commentDecision(session))
    }

    @Test
    fun `prefers one troop target before two troop target even when two troop target is inside picked continent`() {
        val session = testSession(
            phase = TurnPhase.Attack,
            pickedContinentCountryIds = setOf("d"),
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 4, defenderTroops = 1),
                legalAttack("c", "d", attackerTroops = 6, defenderTroops = 2),
            ),
        )

        val objective = JeffreyGetCardGoal.createObjectives(session).single()

        assertTrue(objective is JeffreyGetCardObjective)
        val action = objective.createAttackAction(session, Random(1))
        assertTrue(action is GameAction.AttackCountry)
        assertEquals("a", action.attackerCountry)
        assertEquals("b", action.defenderCountry)
    }

    @Test
    fun `draft action places all needed troops for selected one troop target`() {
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
        assertEquals(2, action.numberTroops)
        assertEquals("0", action.playerId)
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
        assertEquals("cheap capture targets require more draft troops than available", objective.commentReason(session))
        assertNull(objective.createDraftAction(session, Random(1)))
    }

    @Test
    fun `attack objective is not selectable until selected target has required troops`() {
        val target = JeffreyGetCardTarget(
            attackerCountry = "a",
            defenderCountry = "b",
            defenderTroops = 1,
            attackerTroops = 2,
            requiredAttackerTroops = 4,
        )
        val objective = JeffreyGetCardObjective(target)
        val session = testSession(
            phase = TurnPhase.Attack,
            legalAttacks = mutableListOf(
                legalAttack("a", "b", attackerTroops = 3, defenderTroops = 1),
            ),
        )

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

    private fun testSession(
        phase: TurnPhase,
        draftTroopsRemaining: Int = 0,
        pickedContinentCountryIds: Set<String> = emptySet(),
        legalAttacks: MutableList<AiLegalAttack>,
    ): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(playerId = "0"),
            context = JeffreyAiContext(
                phase = phase,
                nextActionIndex = 7,
                draftTroopsRemaining = draftTroopsRemaining,
                legalAttacks = legalAttacks,
                pickedContinentCountryIds = pickedContinentCountryIds,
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
