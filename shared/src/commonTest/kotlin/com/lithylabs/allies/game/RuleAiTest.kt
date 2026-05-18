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
                TestGoal(TestObjective(strength = 1, action = GameAction.EndDraft(actionIndex = 1))),
                TestGoal(TestObjective(strength = 5, action = GameAction.EndAttack(actionIndex = 5))),
            ),
            random = Random(1),
        )

        assertEquals(GameAction.EndAttack(actionIndex = 5), ai.firstStep())
    }

    private class TestSession : AiSession {
        override val memory: AiMemory = TestMemory()
        override val phase: TurnPhase = TurnPhase.Draft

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
    ) : AiObjective<TestSession> {
        override val goal: AiGoal<TestSession> = TestGoal(this)
        override var status: AiObjectiveStatus = AiObjectiveStatus.Active
        override var statusReason: String? = null

        override fun getPhaseStrength(session: TestSession): Int = strength

        override fun createDraftAction(
            session: TestSession,
            random: Random,
        ): GameAction = action
    }
}
