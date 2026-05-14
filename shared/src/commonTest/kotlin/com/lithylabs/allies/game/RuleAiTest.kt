package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*
import kotlin.test.*

class RuleAiTest {
    @Test
    fun `chooses stronger feasible plan before weaker plan`() {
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
                TestGoal(TestPlan(strength = 1, action = GameAction.EndDraft(actionIndex = 1))),
                TestGoal(TestPlan(strength = 5, action = GameAction.EndAttack(actionIndex = 5))),
            ),
            random = Random(1),
        )

        assertEquals(GameAction.EndAttack(actionIndex = 5), ai.firstStep())
    }

    private class TestSession : AiSession {
        override val memory: AiMemory = TestMemory()

        override fun endPhaseAction(): GameAction =
            GameAction.EndTurn(actionIndex = -1)
    }

    private class TestMemory : AiMemory {
        override var lastKnownActionIndex: Int = 0
    }

    private class TestGoal(
        private val plan: AiPlan<TestSession>,
    ) : AiGoal<TestSession> {
        override fun createPlan(session: TestSession): AiPlan<TestSession> = plan
    }

    private class TestPlan(
        override val strength: Int,
        private val action: GameAction,
    ) : AiPlan<TestSession> {
        override fun isFeasible(session: TestSession): Boolean = true

        override fun createAction(
            session: TestSession,
            random: Random,
        ): GameAction = action
    }
}
