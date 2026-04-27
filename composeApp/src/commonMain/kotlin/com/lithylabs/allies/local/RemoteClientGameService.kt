package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

class RemoteClientGameService(
    private val clientEventBus: ClientEventBus,
    private val gameApi: GameApi,
) : ClientGameService {
    override val playerId: Int = -1

    private var joinedGame: JoinedGameConnection? = null
    private val remoteGameMirror = RemoteGameMirror()
    private val pendingAuthoritativeUpdates = mutableMapOf<String, MutableList<PlayerGameUpdate>>()
    private val pendingSubmissionGameIds = mutableSetOf<String>()

    suspend fun login(username: String): String =
        gameApi.login(username)

    suspend fun playRemote(playerId: String): GameSetup =
        gameApi.playRemote(playerId = playerId)

    suspend fun checkRemotePlayStatus(
        setupId: String,
        playerId: String,
    ): GameSetup = gameApi.checkRemotePlayStatus(setupId = setupId, playerId = playerId)

    suspend fun playCancel(
        setupId: String,
        playerId: String,
    ): PlayCancelResult = gameApi.playCancel(setupId = setupId, playerId = playerId)

    override suspend fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState {
        clearJoinedGame()
        val joinedState = gameApi.joinGame(
            gameId = gameId,
            playerIds = playerIds,
        )
        remoteGameMirror.initialize(joinedState)
        val subscriptions = playerIds.map { resolvedPlayerId ->
            clientEventBus.subscribeToGame(
                gameId = gameId,
                playerId = resolvedPlayerId,
                afterActionIndex = latestActionIndex(joinedState, resolvedPlayerId),
            ) { update ->
                if (gameId in pendingSubmissionGameIds) {
                    pendingAuthoritativeUpdates
                        .getOrPut(gameId) { mutableListOf() }
                        .add(update)
                    return@subscribeToGame
                }
                applyAuthoritativeUpdate(
                    gameId = gameId,
                    update = update,
                    updateListener = updateListener,
                )
            }
        }
        joinedGame = JoinedGameConnection(
            gameId = gameId,
            playerIds = playerIds,
            subscriptions = subscriptions,
            updateListener = updateListener,
        )
        return joinedState
    }

    override suspend fun leaveGame(gameId: String, playerIds: List<Int>) {
        try {
            gameApi.leaveGame(
                gameId = gameId,
                playerIds = playerIds,
            )
        } finally {
            if (joinedGame?.gameId == gameId) {
                clearJoinedGame()
            }
        }
    }

    override suspend fun submitAction(gameId: String, action: GameAction): GameAction {
        val joinedGame = joinedGame?.takeIf { it.gameId == gameId }
            ?: error("Remote game $gameId was not joined")
        val optimisticSteps = remoteGameMirror.submitOptimisticAction(
            gameId = gameId,
            action = action,
        )
        publishSteps(
            updateListener = joinedGame.updateListener,
            playerIds = joinedGame.playerIds,
            steps = optimisticSteps,
        )
        val optimisticViewerStep = GameMgr.toViewSteps(
            steps = optimisticSteps,
            viewerPlayerId = action.playerId,
        ).single()
        pendingSubmissionGameIds += gameId
        val authoritativeStep = gameApi.submitAction(
            gameId = gameId,
            viewerPlayerId = action.playerId,
            action = action,
        )
        pendingSubmissionGameIds -= gameId
        val correctedSteps = remoteGameMirror.reconcileSubmittedAction(
            gameId = gameId,
            actionIndex = action.actionIndex,
            authoritativeAction = authoritativeStep.action,
        )
        if (optimisticViewerStep != authoritativeStep) {
            publishSteps(
                updateListener = joinedGame.updateListener,
                playerIds = joinedGame.playerIds,
                steps = correctedSteps,
            )
        }
        pendingAuthoritativeUpdates.remove(gameId).orEmpty().forEach { update ->
            applyAuthoritativeUpdate(
                gameId = gameId,
                update = update,
                updateListener = joinedGame.updateListener,
            )
        }
        return authoritativeStep.action
    }

    private data class JoinedGameConnection(
        val gameId: String,
        val playerIds: List<Int>,
        val subscriptions: List<EventSubscription>,
        val updateListener: UpdateListener,
    )

    private fun clearJoinedGame() {
        val existingJoinedGame = joinedGame ?: return
        existingJoinedGame.subscriptions.forEach(EventSubscription::unsubscribe)
        pendingSubmissionGameIds -= existingJoinedGame.gameId
        pendingAuthoritativeUpdates.remove(existingJoinedGame.gameId)
        remoteGameMirror.remove(existingJoinedGame.gameId)
        joinedGame = null
    }

    private fun latestActionIndex(
        joinedState: JoinedGameState,
        playerId: Int,
    ): Int =
        joinedState.playerSteps.getValue(playerId).maxOf { step -> step.action.actionIndex }

    private fun applyAuthoritativeUpdate(
        gameId: String,
        update: PlayerGameUpdate,
        updateListener: UpdateListener,
    ) {
        val newSteps = update.steps.filter { step ->
            step.action.actionIndex > remoteGameMirror.latestActionIndex(gameId)
        }
        if (newSteps.isEmpty()) {
            return
        }
        val filteredUpdate = update.copy(steps = newSteps)
        remoteGameMirror.applyAuthoritativeUpdate(
            gameId = gameId,
            steps = newSteps,
        )
        updateListener.receive(GameUpdateMessage(filteredUpdate))
    }

    private fun publishSteps(
        updateListener: UpdateListener,
        playerIds: List<Int>,
        steps: List<GameStep>,
    ) {
        if (steps.isEmpty()) {
            return
        }
        remoteGameMirror.toPlayerUpdates(
            playerIds = playerIds,
            steps = steps,
        ).forEach { update ->
            updateListener.receive(GameUpdateMessage(update))
        }
    }
}
