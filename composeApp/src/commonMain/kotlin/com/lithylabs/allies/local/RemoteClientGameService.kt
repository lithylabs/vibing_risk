package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

class RemoteClientGameService(
    private val updateHub: UpdateSubscriptionHub,
    private val gameApi: GameApi,
) : ClientGameService {
    override val playerId: Int = -1

    private val loginApi by lazy { HttpGameApi() }
    private var activeGame: LocalGameHandle? = null
    private var joinedGame: JoinedGameConnection? = null
    private var pendingSubmissionGameId: String? = null
    private val pendingAuthoritativeUpdates = mutableListOf<GameUpdateMessage>()

    suspend fun login(username: String): Int =
        loginApi.login(
            GameServiceRequest.Login(
                username = username,
            )
        ).playerId

    override suspend fun createGame(
        playerId: Int,
        numberAis: Int,
        mapConfig: MapConfig,
    ): String =
        gameApi.createGame(
            GameServiceRequest.CreateGame(
                playerId = playerId,
                aiCount = numberAis,
                mapConfig = mapConfig,
            )
        ).gameId.also { gameId ->
            val playerIds = listOf(playerId) + generateAiPlayerIds(
                localPlayerId = playerId,
                aiCount = numberAis,
            )
            val playerControllers = playerIds.associateWith { resolvedPlayerId ->
                if (resolvedPlayerId == playerId) PlayerController.Human else PlayerController.RandomAi
            }
            val initialGameState = GameLogic.initializeBoard(
                mapConfig = mapConfig,
                playerIds = playerIds,
                playerControllers = playerControllers,
                random = Random(gameId.hashCode()),
            )
            activeGame = LocalGameHandle(
                gameId = gameId,
                mapConfig = mapConfig,
                steps = GameMgr.createGame(initialGameState).toMutableList(),
            )
            clearJoinedGame()
        }

    override suspend fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState {
        clearJoinedGame()
        val authoritativeConnectionId = "authoritative-$gameId-${playerIds.sorted().joinToString("-")}"
        val authoritativeListener = UpdateListener { message ->
            val gameUpdate = (message as? GameUpdateMessage) ?: return@UpdateListener
            if (pendingSubmissionGameId == gameId) {
                pendingAuthoritativeUpdates += gameUpdate
                return@UpdateListener
            }
            applyAuthoritativeUpdate(gameId, gameUpdate.update.steps)
            updateListener.receive(gameUpdate)
        }
        updateHub.registerConnection(authoritativeConnectionId, authoritativeListener)
        playerIds.forEach { resolvedPlayerId ->
            updateHub.subscribeToGame(authoritativeConnectionId, gameId, resolvedPlayerId)
        }
        joinedGame = JoinedGameConnection(
            gameId = gameId,
            playerIds = playerIds,
            authoritativeConnectionId = authoritativeConnectionId,
            updateListener = updateListener,
            authoritativeListener = authoritativeListener,
        )
        val joinedState = gameApi.joinGame(
            GameServiceRequest.JoinGame(
                gameId = gameId,
                playerIds = playerIds,
            )
        ).state
        activeGame = requireGame(gameId).copy(mapConfig = joinedState.mapConfig)
        return joinedState
    }

    override suspend fun leaveGame(gameId: String, playerIds: List<Int>) {
        try {
            gameApi.leaveGame(
                GameServiceRequest.LeaveGame(
                    gameId = gameId,
                    playerIds = playerIds,
                )
            )
        } finally {
            if (joinedGame?.gameId == gameId) {
                clearJoinedGame()
            }
        }
    }

    override suspend fun submitAction(gameId: String, action: GameAction): ClientSubmitActionResult {
        val game = requireGame(gameId)
        val optimisticResult = GameMgr.submitAction(
            existingSteps = game.steps,
            mapConfig = game.mapConfig,
            gameId = gameId,
            action = action,
            continueAiTurns = false,
        )
        val optimisticActionStep = optimisticResult.actionStep
        game.steps += optimisticActionStep
        publishSteps(
            updateListener = joinedGame?.takeIf { it.gameId == gameId }?.updateListener,
            playerIds = joinedGame?.playerIds.orEmpty(),
            steps = listOf(optimisticActionStep),
        )
        val optimisticStep = GameViewStep(
            action = optimisticActionStep.action,
            view = GameMgr.convertToView(optimisticActionStep.gameState, playerId),
        )

        pendingSubmissionGameId = gameId
        val response = try {
            gameApi.submitAction(
                GameServiceRequest.SubmitAction(
                    gameId = gameId,
                    viewerPlayerId = playerId,
                    action = action,
                )
            )
        } finally {
            pendingSubmissionGameId = null
        }
        val queuedUpdates = pendingAuthoritativeUpdates.toList()
        pendingAuthoritativeUpdates.clear()
        val authoritativeStep = response.playerStep ?: error("Missing authoritative playerStep")
        val wasReconciled = optimisticStep != authoritativeStep
        val appliedSteps = replaceMirrorSteps(
            gameId = gameId,
            actionIndex = action.actionIndex,
            authoritativeActions = listOf(authoritativeStep.action),
        )
        if (wasReconciled) {
            dispatchCorrection(gameId, appliedSteps)
        }
        queuedUpdates.forEach { gameUpdate ->
            applyAuthoritativeUpdate(gameId, gameUpdate.update.steps)
            joinedGame?.takeIf { it.gameId == gameId }?.updateListener?.receive(gameUpdate)
        }
        return ClientSubmitActionResult.Accepted(
            resolvedAction = null,
            wasReconciled = wasReconciled,
        )
    }

    private data class LocalGameHandle(
        val gameId: String,
        val mapConfig: MapConfig,
        val steps: MutableList<GameStep>,
    )

    private data class JoinedGameConnection(
        val gameId: String,
        val playerIds: List<Int>,
        val authoritativeConnectionId: String,
        val updateListener: UpdateListener,
        val authoritativeListener: UpdateListener,
    )

    private fun applyAuthoritativeUpdate(
        gameId: String,
        steps: List<GameViewStep>,
    ) {
        if (steps.isEmpty()) {
            return
        }
        replaceMirrorSteps(
            gameId = gameId,
            actionIndex = steps.first().action.actionIndex,
            authoritativeActions = steps.map(GameViewStep::action),
        )
    }

    private fun replaceMirrorSteps(
        gameId: String,
        actionIndex: Int,
        authoritativeActions: List<GameAction>,
    ): List<GameStep> {
        val game = requireGame(gameId)
        val baseSteps = game.steps.filter { it.action.actionIndex < actionIndex }
        val trailingActions = game.steps
            .filter { it.action.actionIndex > actionIndex + authoritativeActions.size - 1 }
            .map(GameStep::action)
        val rebuiltSteps = GameMgr.appendResolvedActions(baseSteps, authoritativeActions + trailingActions)
        game.steps.clear()
        game.steps += rebuiltSteps
        return rebuiltSteps.filter { it.action.actionIndex in actionIndex until actionIndex + authoritativeActions.size }
    }

    private fun dispatchCorrection(
        gameId: String,
        correctedSteps: List<GameStep>,
    ) {
        publishSteps(
            updateListener = joinedGame?.takeIf { it.gameId == gameId }?.updateListener,
            playerIds = joinedGame?.playerIds.orEmpty(),
            steps = correctedSteps,
        )
    }

    private fun clearJoinedGame() {
        val existingJoinedGame = joinedGame ?: return
        updateHub.unsubscribeFromGame(existingJoinedGame.authoritativeConnectionId, existingJoinedGame.gameId)
        updateHub.unregisterConnection(
            existingJoinedGame.authoritativeConnectionId,
            existingJoinedGame.authoritativeListener,
        )
        joinedGame = null
        pendingSubmissionGameId = null
        pendingAuthoritativeUpdates.clear()
    }

    private fun requireGame(gameId: String): LocalGameHandle =
        activeGame?.takeIf { it.gameId == gameId }
            ?: error("Remote game $gameId was not found")

    private fun publishSteps(
        updateListener: UpdateListener?,
        playerIds: List<Int>,
        steps: List<GameStep>,
    ) {
        if (updateListener == null || steps.isEmpty()) {
            return
        }
        GameMgr.toPlayerUpdates(
            steps = steps,
            playerIds = playerIds,
        ).forEach { update ->
            updateListener.receive(GameUpdateMessage(update))
        }
    }

    private fun generateAiPlayerIds(
        localPlayerId: Int,
        aiCount: Int,
    ): List<Int> = buildList {
        var nextPlayerId = 0
        repeat(aiCount) {
            while (nextPlayerId == localPlayerId || nextPlayerId in this) {
                nextPlayerId++
            }
            add(nextPlayerId)
            nextPlayerId++
        }
    }
}
