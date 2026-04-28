package com.lithylabs.allies.local

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*

class RemoteGameMirror {
    private val gamesById = mutableMapOf<String, MirrorGameHandle>()

    fun initialize(joinedState: JoinedGameState) {
        gamesById[joinedState.gameId] = MirrorGameHandle(
            gameId = joinedState.gameId,
            mapConfig = joinedState.mapConfig,
            steps = joinedState.initialSteps.toMutableList(),
        )
    }

    fun remove(gameId: String) {
        gamesById.remove(gameId)
    }

    fun submitOptimisticAction(
        gameId: String,
        action: GameAction,
        playerIds: List<Int>,
    ): List<PlayerGameUpdate> {
        val game = requireGame(gameId)
        val latestViewStep = game.steps.lastOrNull()
            ?: error("Remote mirror for game $gameId has no steps")
        val optimisticLatestStep = GameStep(
            action = latestViewStep.action,
            gameState = latestViewStep.view.toOptimisticGameState(viewerPlayerId = action.playerId),
        )
        val optimisticStep = GameMgr.submitAction(
            latestStep = optimisticLatestStep,
            mapConfig = game.mapConfig,
            gameId = gameId,
            action = action,
        )
        val viewerStep = GameMgr.toViewSteps(listOf(optimisticStep), action.playerId).single()
        game.steps += viewerStep
        return GameMgr.toPlayerUpdates(
            steps = listOf(optimisticStep),
            playerIds = playerIds,
        )
    }

    fun reconcileSubmittedAction(
        gameId: String,
        playerId: Int,
        authoritativeStep: GameViewStep,
    ): List<PlayerGameUpdate> {
        val game = requireGame(gameId)
        replaceFrom(
            steps = game.steps,
            actionIndex = authoritativeStep.action.actionIndex,
            newSteps = listOf(authoritativeStep),
        )
        return listOf(PlayerGameUpdate(playerId, listOf(authoritativeStep)))
    }

    fun applyAuthoritativeUpdate(
        gameId: String,
        steps: List<GameViewStep>,
    ) {
        if (steps.isEmpty()) {
            return
        }
        val game = requireGame(gameId)
        replaceFrom(
            steps = game.steps,
            actionIndex = steps.first().action.actionIndex,
            newSteps = steps,
        )
    }

    fun latestActionIndex(gameId: String): Int =
        requireGame(gameId).steps.maxOf { step -> step.action.actionIndex }

    private fun requireGame(gameId: String): MirrorGameHandle =
        gamesById[gameId]
            ?: error("Remote mirror for game $gameId was not initialized")

    private fun replaceFrom(
        steps: MutableList<GameViewStep>,
        actionIndex: Int,
        newSteps: List<GameViewStep>,
    ) {
        steps.removeAll { step -> step.action.actionIndex >= actionIndex }
        steps += newSteps
    }

    private data class MirrorGameHandle(
        val gameId: String,
        val mapConfig: MapConfig,
        val steps: MutableList<GameViewStep>,
    )
}
