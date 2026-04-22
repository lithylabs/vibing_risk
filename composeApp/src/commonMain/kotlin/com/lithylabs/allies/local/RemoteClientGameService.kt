package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import com.lithylabs.allies.ui.*
import kotlinx.coroutines.*

class RemoteClientGameService : ClientGameService {
    override val playerId: Int = -1

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var mapConfig: MapConfig? = null
    private val optimisticUpdateSubscriptionHub = LocalUpdateSubscriptionHub()
    private val authoritativeUpdateSubscriptionHub = LocalUpdateSubscriptionHub()
    private val localGameStore = InMemoryGameStore()
    private val localGameService by lazy {
        GameService(
            gameStore = localGameStore,
            updateSubscriptionHub = optimisticUpdateSubscriptionHub,
            mapConfig = requireMapConfig(),
        )
    }
    private val gameApi by lazy {
        SimulatedGameApi(
            lambda = SimulatedGameServiceLambda(
                mapConfig = requireMapConfig(),
                updateSubscriptionHub = authoritativeUpdateSubscriptionHub,
            )
        )
    }
    private val joinedGames = mutableMapOf<String, JoinedConnection>()
    private val pendingAuthoritativeUpdates = mutableMapOf<String, MutableList<GameUpdateMessage>>()
    private val pendingSubmissionGameIds = mutableSetOf<String>()

    init {
        serviceScope.launch {
            mapConfig = loadMapConfig()
        }
    }

    override fun createGame(playerId: Int, numberAis: Int): String =
        gameApi.createGame(
            GameServiceRequest.CreateGame(
                playerId = playerId,
                aiCount = numberAis,
            )
        ).gameId.also { gameId ->
            val playerIds = listOf(playerId) + generateAiPlayerIds(
                localPlayerId = playerId,
                aiCount = numberAis,
            )
            val playerControllers = playerIds.associateWith { resolvedPlayerId ->
                if (resolvedPlayerId == playerId) PlayerController.Human else PlayerController.RandomAi
            }
            localGameService.createGame(
                gameId = gameId,
                playerIds = playerIds,
                playerControllers = playerControllers,
            )
        }

    override fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState {
        val optimisticConnectionId = "optimistic-$gameId-${playerIds.sorted().joinToString("-")}"
        optimisticUpdateSubscriptionHub.registerConnection(optimisticConnectionId, updateListener)
        playerIds.forEach { playerId ->
            optimisticUpdateSubscriptionHub.subscribeToGame(optimisticConnectionId, gameId, playerId)
        }
        val authoritativeConnectionId = "authoritative-$gameId-${playerIds.sorted().joinToString("-")}"
        val authoritativeListener = UpdateListener { message ->
            val gameUpdate = (message as? GameUpdateMessage) ?: return@UpdateListener
            if (gameId in pendingSubmissionGameIds) {
                pendingAuthoritativeUpdates.getOrPut(gameId) { mutableListOf() }.add(gameUpdate)
                return@UpdateListener
            }
            applyAuthoritativeUpdate(gameId, gameUpdate.update.steps)
            updateListener.receive(gameUpdate)
        }
        authoritativeUpdateSubscriptionHub.registerConnection(authoritativeConnectionId, authoritativeListener)
        playerIds.forEach { playerId ->
            authoritativeUpdateSubscriptionHub.subscribeToGame(authoritativeConnectionId, gameId, playerId)
        }
        joinedGames[gameId] = JoinedConnection(
            playerIds = playerIds,
            optimisticConnectionId = optimisticConnectionId,
            authoritativeConnectionId = authoritativeConnectionId,
            updateListener = updateListener,
            authoritativeListener = authoritativeListener,
        )
        return gameApi.joinGame(
            GameServiceRequest.JoinGame(
                gameId = gameId,
                playerIds = playerIds,
            )
        ).state
    }

    override fun leaveGame(gameId: String, playerIds: List<Int>) {
        val joinedConnection = joinedGames.remove(gameId)
        try {
            gameApi.leaveGame(
                GameServiceRequest.LeaveGame(
                    gameId = gameId,
                    playerIds = playerIds,
                )
            )
        } finally {
            if (joinedConnection != null) {
                optimisticUpdateSubscriptionHub.unsubscribeFromGame(joinedConnection.optimisticConnectionId, gameId)
                optimisticUpdateSubscriptionHub.unregisterConnection(joinedConnection.optimisticConnectionId, joinedConnection.updateListener)
                authoritativeUpdateSubscriptionHub.unsubscribeFromGame(joinedConnection.authoritativeConnectionId, gameId)
                authoritativeUpdateSubscriptionHub.unregisterConnection(
                    joinedConnection.authoritativeConnectionId,
                    joinedConnection.authoritativeListener,
                )
            }
        }
    }

    override fun submitAction(gameId: String, action: GameAction): ClientSubmitActionResult {
        val optimisticResult = localGameService.submitAction(
            gameId = gameId,
            action = action,
            continueAiTurns = false,
            publishSubmittedSteps = true,
            publishAiSteps = false,
        )
        val optimisticSteps = optimisticResult.submittedSteps.map { step ->
            GameViewStep(
                action = step.action,
                view = GameMgr.convertToView(step.gameState, playerId),
            )
        }

        pendingSubmissionGameIds += gameId
        val response = try {
            gameApi.submitAction(
                GameServiceRequest.SubmitAction(
                    gameId = gameId,
                    viewerPlayerId = playerId,
                    action = action,
                )
            )
        } finally {
            pendingSubmissionGameIds -= gameId
        }
        val queuedUpdates = pendingAuthoritativeUpdates.remove(gameId).orEmpty()
        val authoritativeSteps = response.playerSteps
        val wasReconciled = optimisticSteps != authoritativeSteps
        val appliedSteps = replaceMirrorSteps(
            gameId = gameId,
            actionIndex = action.actionIndex,
            authoritativeActions = authoritativeSteps.map(GameViewStep::action),
        )
        if (wasReconciled) {
            dispatchCorrection(gameId, appliedSteps)
        }
        queuedUpdates.forEach { gameUpdate ->
            applyAuthoritativeUpdate(gameId, gameUpdate.update.steps)
            joinedGames[gameId]?.updateListener?.receive(gameUpdate)
        }
        return ClientSubmitActionResult.Accepted(
            resolvedAction = null,
            wasReconciled = wasReconciled,
        )
    }

    private data class JoinedConnection(
        val playerIds: List<Int>,
        val optimisticConnectionId: String,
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
        val game = localGameStore.getGame(gameId)
        val baseSteps = game.steps.filter { it.action.actionIndex < actionIndex }
        val trailingActions = game.steps
            .filter { it.action.actionIndex > actionIndex + authoritativeActions.size - 1 }
            .map(GameStep::action)
        val rebuiltGame = game.copy(
            steps = GameMgr.appendResolvedActions(baseSteps, authoritativeActions + trailingActions),
        )
        localGameStore.storeGame(rebuiltGame)
        return rebuiltGame.steps.filter { it.action.actionIndex in actionIndex until actionIndex + authoritativeActions.size }
    }

    private fun dispatchCorrection(
        gameId: String,
        correctedSteps: List<GameStep>,
    ) {
        val joinedConnection = joinedGames[gameId] ?: return
        joinedConnection.playerIds.forEach { viewerPlayerId ->
            val update = PlayerGameUpdate(
                playerId = viewerPlayerId,
                steps = GameMgr.toViewSteps(correctedSteps, viewerPlayerId),
            )
            joinedConnection.updateListener.receive(GameUpdateMessage(update))
        }
    }

    private fun requireMapConfig(): MapConfig =
        mapConfig ?: error("LocalClientGameService mapConfig has not been configured")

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
