package com.lithylabs.allies.local

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

class RemoteGameMirror(
    private val reconciler: RemoteGameReconciler = RemoteGameReconciler(),
) {
    private val gamesById = mutableMapOf<String, MirrorGameHandle>()

    fun initialize(joinedState: JoinedGameState) {
        gamesById[joinedState.gameId] = MirrorGameHandle(
            gameId = joinedState.gameId,
            mapConfig = joinedState.mapConfig,
            steps = rebuildSteps(joinedState).toMutableList(),
        )
    }

    fun remove(gameId: String) {
        gamesById.remove(gameId)
    }

    fun submitOptimisticAction(
        gameId: String,
        action: GameAction,
    ): List<GameStep> {
        val game = requireGame(gameId)
        val submitResult = GameMgr.submitAction(
            existingSteps = game.steps,
            mapConfig = game.mapConfig,
            gameId = gameId,
            action = action,
            continueAiTurns = false,
        )
        return listOf(submitResult.actionStep).also(game.steps::addAll)
    }

    fun reconcileSubmittedAction(
        gameId: String,
        actionIndex: Int,
        authoritativeAction: GameAction,
    ): List<GameStep> =
        reconcile(
            gameId = gameId,
            actionIndex = actionIndex,
            authoritativeActions = listOf(authoritativeAction),
        )

    fun applyAuthoritativeUpdate(
        gameId: String,
        steps: List<GameViewStep>,
    ) {
        if (steps.isEmpty()) {
            return
        }
        reconcile(
            gameId = gameId,
            actionIndex = steps.first().action.actionIndex,
            authoritativeActions = steps.map(GameViewStep::action),
        )
    }

    fun latestActionIndex(gameId: String): Int =
        requireGame(gameId).steps.maxOf { step -> step.action.actionIndex }

    fun toPlayerUpdates(
        playerIds: List<Int>,
        steps: List<GameStep>,
    ): List<PlayerGameUpdate> =
        GameMgr.toPlayerUpdates(
            steps = steps,
            playerIds = playerIds,
        )

    private fun reconcile(
        gameId: String,
        actionIndex: Int,
        authoritativeActions: List<GameAction>,
    ): List<GameStep> {
        val game = requireGame(gameId)
        val reconciliation = reconciler.reconcile(
            existingSteps = game.steps,
            actionIndex = actionIndex,
            authoritativeActions = authoritativeActions,
        )
        game.steps.clear()
        game.steps += reconciliation.rebuiltSteps
        return reconciliation.correctedSteps
    }

    private fun rebuildSteps(joinedState: JoinedGameState): List<GameStep> {
        val referenceSteps = joinedState.playerSteps.values.firstOrNull()
            ?: error("Joined game ${joinedState.gameId} has no player history.")
        require(referenceSteps.isNotEmpty()) {
            "Joined game ${joinedState.gameId} has no steps."
        }

        val latestView = referenceSteps.last().view
        val playerIds = latestView.players.map(PlayerView::id)
        val playerControllers = latestView.players.associate { player ->
            player.id to when (player.playerType) {
                PlayerType.Human -> PlayerController.Human
                PlayerType.AI -> PlayerController.RandomAi
            }
        }
        val initialGameState = GameLogic.initializeBoard(
            mapConfig = joinedState.mapConfig,
            playerIds = playerIds,
            playerControllers = playerControllers,
            random = Random(joinedState.gameId.hashCode()),
        )
        val authoritativeActions = referenceSteps.map(GameViewStep::action)
        return authoritativeActions.mapIndexed { index, action ->
            GameStep(
                action = action,
                gameState = GameLogic.projectActions(
                    initialGameState = initialGameState,
                    actions = authoritativeActions.take(index + 1),
                ),
            )
        }
    }

    private fun requireGame(gameId: String): MirrorGameHandle =
        gamesById[gameId]
            ?: error("Remote mirror for game $gameId was not initialized")

    private data class MirrorGameHandle(
        val gameId: String,
        val mapConfig: MapConfig,
        val steps: MutableList<GameStep>,
    )
}
