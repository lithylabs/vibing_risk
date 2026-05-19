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
            newGameSteps = listOf(
                GameStep(
                    action = GameAction.StartGame(actionIndex = 0, playerId = "0"),
                    gameState = testGameState(),
                )
            ),
            session = TestSession(),
            skills = listOf(
                TestGoal(TestObjective(strength = 1, action = GameAction.EndDraft(actionIndex = 1), name = "WeakObjective")),
                TestGoal(TestObjective(strength = 5, action = GameAction.EndAttack(actionIndex = 5), name = "StrongObjective")),
            ),
            random = Random(1),
        )

        val action = ai.firstStep()

        assertEquals(GameAction.EndAttack(actionIndex = 5), action.withoutComment())
        assertContains(action.comment.orEmpty(), "Selected: StrongObjective")
        assertContains(action.comment.orEmpty(), "1. StrongObjective | Active | 5")
        assertContains(action.comment.orEmpty(), "2. WeakObjective | Active | 1")
    }

    @Test
    fun `ends turn after ai fortifies instead of selecting another objective`() {
        val ai = RuleAi(
            mapConfig = testMapConfig(),
            session = TestSession(phase = TurnPhase.Fortify),
            skills = listOf(
                TestGoal(
                    TestObjective(
                        strength = 100,
                        action = GameAction.FortifyCountry(
                            actionIndex = 3,
                            sourceCountry = "a",
                            targetCountry = "b",
                        ),
                        name = "FortifyAgain",
                    )
                )
            ),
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
        override fun createObjective(session: TestSession): AiObjective<TestSession> = objective
    }

    private class TestObjective(
        private val strength: Int,
        private val action: GameAction,
        name: String,
    ) : AiObjective<TestSession> {
        override val goal: AiGoal<TestSession> = TestGoal(this)
        override var status: AiObjectiveStatus = AiObjectiveStatus.Active
        override var statusReason: String? = null
        override val commentName: String = name

        override fun getPhaseStrength(session: TestSession): Int = strength

        override fun createDraftAction(
            session: TestSession,
            random: Random,
        ): GameAction = action

        override fun createFortifyAction(
            session: TestSession,
            random: Random,
        ): GameAction = action
    }
}
