package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class RuleAiTest {
    @Test
    fun `chooses stronger phase objective before weaker objective`() {
        val ai = RuleAi(
            mapConfig = testMapConfig(),
            session = TestSession(),
            combatSkills = listOf(
                TestGoal(WeakObjective(action = GameAction.EndDraft(actionIndex = 1))),
                TestGoal(StrongObjective(action = GameAction.EndAttack(actionIndex = 5))),
            ),
            objectiveRanking = testObjectiveRanking,
            random = Random(1),
        )

        val action = ai.firstStep()

        assertEquals(GameAction.EndAttack(actionIndex = 5), action.withoutComment())
        assertContains(action.comment.orEmpty(), "Selected: Strong")
        assertContains(action.comment.orEmpty(), "Strong (active)")
        assertContains(action.comment.orEmpty(), "Weak (active)")
    }

    @Test
    fun `marks higher ranked objective no action when it cannot act in phase`() {
        val ai = RuleAi(
            mapConfig = testMapConfig(),
            session = TestSession(),
            combatSkills = listOf(
                TestGoal(NoActionObjective()),
                TestGoal(WeakObjective(action = GameAction.EndDraft(actionIndex = 1))),
            ),
            objectiveRanking = testObjectiveRanking,
            random = Random(1),
        )

        val action = ai.firstStep()

        assertEquals(GameAction.EndDraft(actionIndex = 1), action.withoutComment())
        assertContains(action.comment.orEmpty(), "NoAction (noAction)")
        assertContains(action.comment.orEmpty(), "Weak (active)")
    }

    @Test
    fun `objective comment includes decision before reason`() {
        val ai = RuleAi(
            mapConfig = testMapConfig(),
            session = TestSession(),
            combatSkills = listOf(
                TestGoal(
                    DecisionObjective(
                        action = GameAction.EndDraft(actionIndex = 1),
                    )
                ),
            ),
            objectiveRanking = testObjectiveRanking,
            random = Random(1),
        )

        val action = ai.firstStep()

        assertContains(action.comment.orEmpty(), "Decision (active): spain -> france | one troop")
    }

    @Test
    fun `objective comment omits separator when decision is missing`() {
        val ai = RuleAi(
            mapConfig = testMapConfig(),
            session = TestSession(),
            combatSkills = listOf(
                TestGoal(
                    ReasonOnlyObjective(
                        action = GameAction.EndDraft(actionIndex = 1),
                    )
                ),
            ),
            objectiveRanking = testObjectiveRanking,
            random = Random(1),
        )

        val action = ai.firstStep()

        assertContains(action.comment.orEmpty(), "ReasonOnly (active): no legal targets")
    }

    @Test
    fun `active objective without phase action fails instead of ending phase`() {
        val ai = RuleAi(
            mapConfig = testMapConfig(),
            session = TestSession(),
            combatSkills = listOf(
                TestGoal(ActiveWithoutActionObjective()),
            ),
            objectiveRanking = testObjectiveRanking,
            random = Random(1),
        )

        val error = assertFailsWith<IllegalStateException> {
            ai.firstStep()
        }

        assertEquals("Active objective ActiveWithoutAction did not create an action for Draft", error.message)
    }

    @Test
    fun `ends turn after ai fortifies instead of selecting another objective`() {
        val ai = RuleAi(
            mapConfig = testMapConfig(),
            session = TestSession(phase = TurnPhase.Fortify),
            combatSkills = listOf(
                TestGoal(
                    FortifyAgainObjective(
                        action = GameAction.FortifyCountry(
                            actionIndex = 3,
                            sourceCountry = "a",
                            targetCountry = "b",
                        ),
                    )
                )
            ),
            objectiveRanking = testObjectiveRanking,
            random = Random(1),
        )

        val action = ai.nextAction(
            gameState = testGameState().copy(phase = TurnPhase.Fortify),
            lastAction = GameAction.FortifyCountry(
                actionIndex = 2,
                sourceCountry = "a",
                targetCountry = "b",
                playerId = "0",
            ),
        )

        assertEquals(GameAction.EndTurn(actionIndex = -1), action)
    }

    private class TestSession(
        override val phase: TurnPhase = TurnPhase.Draft,
    ) : AiSession {
        override val memory: AiMemory = TestMemory()

        override fun endPhaseAction(): GameAction =
            GameAction.EndTurn(actionIndex = -1)
    }

    private class TestMemory : AiMemory {
        override var lastKnownActionIndex: Int = 0
    }

    private class TestGoal(
        private val objective: AiObjective<TestSession>,
    ) : AiGoal<TestSession> {
        override fun createObjectives(session: TestSession): List<AiObjective<TestSession>> =
            listOf(objective)
    }

    private abstract class TestObjective(
        private val action: GameAction,
    ) : AiObjective<TestSession> {
        override val goal: AiGoal<TestSession> = TestGoal(this)
        override var status: AiObjectiveStatus = AiObjectiveStatus.Active
        override var statusReason: String? = null

        override fun processLastMove(
            session: TestSession,
            lastAction: GameAction?,
            objectives: List<AiObjective<TestSession>>,
        ): AiObjectiveStatus =
            AiObjectiveStatus.Active

        override fun createDraftAction(
            session: TestSession,
            random: Random,
        ): GameAction? = action

        override fun createFortifyAction(
            session: TestSession,
            random: Random,
        ): GameAction? = action
    }

    private class WeakObjective(action: GameAction) : TestObjective(action)

    private class StrongObjective(action: GameAction) : TestObjective(action)

    private class FortifyAgainObjective(action: GameAction) : TestObjective(action)

    private class DecisionObjective(action: GameAction) : TestObjective(action) {
        override fun commentDecision(session: TestSession): String = "spain -> france"

        override fun commentReason(session: TestSession): String = "one troop"
    }

    private class ReasonOnlyObjective(action: GameAction) : TestObjective(action) {
        override fun commentReason(session: TestSession): String = "no legal targets"
    }

    private class ActiveWithoutActionObjective : AiObjective<TestSession> {
        override val goal: AiGoal<TestSession> = TestGoal(this)
        override var status: AiObjectiveStatus = AiObjectiveStatus.Active
        override var statusReason: String? = null
    }

    private class NoActionObjective : AiObjective<TestSession> {
        override val goal: AiGoal<TestSession> = TestGoal(this)
        override var status: AiObjectiveStatus = AiObjectiveStatus.Active
        override var statusReason: String? = null
        override val commentName: String = "NoAction"

        override fun processLastMove(
            session: TestSession,
            lastAction: GameAction?,
            objectives: List<AiObjective<TestSession>>,
        ): AiObjectiveStatus =
            AiObjectiveStatus.NoAction
    }

    private val testObjectiveRanking = ObjectiveRanking(
        mapOf(
            WeakObjective::class to 1,
            StrongObjective::class to 5,
            NoActionObjective::class to 10,
            DecisionObjective::class to 20,
            ReasonOnlyObjective::class to 20,
            FortifyAgainObjective::class to 100,
            ActiveWithoutActionObjective::class to 100,
        )
    )
}
