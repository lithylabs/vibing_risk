package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

object JeffreyAi {
    fun create(playerId: String): Ai = JeffreyAiInstance(playerId)

    fun nextAction(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
        aiActionsThisTurn: List<GameAction> = emptyList(),
    ): GameAction {
        val currentPlayerId = gameState.currentPlayerId
        val latestAction = aiActionsThisTurn.lastOrNull()
            ?: GameAction.StartGame(
                actionIndex = (gameState.nextActionIndex - 1).coerceAtLeast(0),
                playerId = currentPlayerId,
            )
        val session = JeffreyAiSession(
            memory = JeffreyMemory(
                lastKnownActionIndex = latestAction.actionIndex,
                playerId = currentPlayerId,
            ),
            context = JeffreyAiContext(
                phase = gameState.phase,
                nextActionIndex = gameState.nextActionIndex,
                attackActionsThisTurn = aiActionsThisTurn.count { action -> action is GameAction.AttackCountry },
            ),
        )
        return JeffreyRuleAi(
            mapConfig = mapConfig,
            newGameSteps = listOf(
                GameStep(
                    action = latestAction,
                    gameState = gameState,
                )
            ),
            session = session,
            random = random,
        ).firstStep()
    }

    private class JeffreyAiInstance(
        private val playerId: String,
    ) : Ai {
        private val memory = JeffreyMemory(playerId = playerId)
        private var ruleAi: JeffreyRuleAi? = null

        override fun getMemoryId(): String = "jeffrey:$playerId"

        override fun getActionHistoryIndex(): Int = memory.lastKnownActionIndex

        override fun seed(input: AiSeedInput) {
            require(input.playerId == playerId) {
                "JeffreyAi was created for $playerId but seeded for ${input.playerId}."
            }
            input.memory
                ?.let { loadedMemory ->
                    memory.lastKnownActionIndex = loadedMemory.lastKnownActionIndex
                }
            input.actionHistory.maxOfOrNull(GameAction::actionIndex)
                ?.let { actionIndex -> memory.lastKnownActionIndex = actionIndex }
            val latestAction = input.lastAction
                ?: GameAction.StartGame(
                    actionIndex = (input.gameState.nextActionIndex - 1).coerceAtLeast(0),
                    playerId = playerId,
                )
            ruleAi = JeffreyRuleAi(
                mapConfig = input.mapConfig,
                newGameSteps = listOf(
                    GameStep(
                        action = latestAction,
                        gameState = input.gameState,
                    )
                ),
                session = JeffreyAiSession(
                    memory = memory,
                    context = JeffreyAiContext(
                        phase = input.gameState.phase,
                        nextActionIndex = input.gameState.nextActionIndex,
                    ),
                ),
                random = input.random,
            )
        }

        override fun firstAction(): GameAction =
            requireRuleAi().firstStep()

        override fun nextAction(
            gameState: GameState,
            lastAction: GameAction,
        ): GameAction =
            requireRuleAi().nextStep(
                GameStep(
                    action = lastAction,
                    gameState = gameState,
                )
            )

        override fun exportMemory(): JeffreyMemory = memory

        private fun requireRuleAi(): JeffreyRuleAi =
            ruleAi ?: error("JeffreyAi must be seeded before requesting actions.")
    }
}
