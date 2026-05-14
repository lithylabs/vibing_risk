package com.lithylabs.allies.game

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*
import kotlin.test.*

class JeffreyAiTurnTest {
    @Test
    fun `jeffrey ai completes a full turn after human ends turn on default map`() {
        val players = GamePlayerFactory.createPlayers(
            humanIds = listOf("0"),
            aiControllers = listOf(PlayerController.JeffreyAi),
            random = Random(1),
        )
        var previousAction: GameAction? = null
        var state = GameLogic.createInitialAction(
            mapConfig = DefaultMapConfig.value,
            players = players,
            random = Random(1),
        ).also { initialStep ->
            previousAction = initialStep.action
        }.gameState

        while (state.phase == TurnPhase.Draft && state.playerResources > 0) {
            val country = state.map.entries.first { (_, country) -> country.ownerId == "0" }.key
            val applied = GameLogic.applyAction(
                gameState = state,
                mapConfig = DefaultMapConfig.value,
                action = GameAction.AdjustDraftTroops(
                    actionIndex = state.nextActionIndex,
                    country = country,
                    numberTroops = state.playerResources,
                ),
                previousAction = previousAction,
            )
            previousAction = applied.action
            state = applied.gameState
        }

        state = applyHumanAction(state, previousAction, GameAction.EndDraft(state.nextActionIndex))
            .also { previousAction = it.action }
            .gameState
        val endAttack = applyHumanAction(state, previousAction, GameAction.EndAttack(state.nextActionIndex))
        previousAction = endAttack.action
        state = endAttack.gameState
        val gameId = "jeffrey-turn"
        val gameStore = InMemoryGameStore()
        gameStore.createGame(
            game = GameEntity(
                id = gameId,
                lastActionIndex = state.nextActionIndex - 1,
                initialGameState = state,
                currentGameState = state,
            ),
            actions = listOf(previousAction.toEntity(gameId)),
        )
        val gamePlayService = GamePlayService(
            gameStore = gameStore,
            mapConfigForGame = { DefaultMapConfig.value },
        )

        val result = gamePlayService.submitAction(
            gameId = gameId,
            action = GameAction.EndTurn(state.nextActionIndex),
        )

        assertTrue(result.aiActions.isNotEmpty())
        assertTrue(result.aiActions.last().action is GameAction.EndTurn)
        assertEquals("0", result.aiActions.last().gameState.currentPlayerId)
    }

    private fun applyHumanAction(
        gameState: GameState,
        previousAction: GameAction?,
        action: GameAction,
    ): AppliedGameAction =
        GameLogic.applyAction(
            gameState = gameState,
            mapConfig = DefaultMapConfig.value,
            action = action,
            previousAction = previousAction,
        )
}
