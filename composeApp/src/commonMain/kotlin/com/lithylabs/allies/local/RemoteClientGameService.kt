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
    private val playerTurnListeners = linkedSetOf<PlayerTurnListener>()

    override fun addPlayerTurnListener(listener: PlayerTurnListener): EventSubscription {
        playerTurnListeners += listener
        return EventSubscription { playerTurnListeners -= listener }
    }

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
        playerId: Int,
        updateListener: PlayerUpdateListener,
    ): JoinedGameState {
        if (joinedGame?.gameId != gameId) {
            clearJoinedGame()
        }
        val joinedState = gameApi.joinGame(
            gameId = gameId,
            playerId = playerId,
        )
        if (joinedGame == null) {
            remoteGameMirror.initialize(joinedState)
        }
        val subscription = clientEventBus.subscribeToGame(
            gameId = gameId,
            playerId = playerId,
            afterActionIndex = latestActionIndex(joinedState),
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
        joinedGame = joinedGame
            ?.takeIf { it.updateListener === updateListener }
            ?.let { existingConnection ->
                existingConnection.copy(
                    playerIds = (existingConnection.playerIds + playerId).distinct(),
                    subscriptions = existingConnection.subscriptions + subscription,
                )
            }
            ?: JoinedGameConnection(
                gameId = gameId,
                playerIds = listOf(playerId),
                subscriptions = listOf(subscription),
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
        println("authoritativeStep: $authoritativeStep")
        notifyTurnChanges(listOf(authoritativeStep.action))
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
        val updateListener: PlayerUpdateListener,
    )

    private fun clearJoinedGame() {
        val existingJoinedGame = joinedGame ?: return
        existingJoinedGame.subscriptions.forEach(EventSubscription::unsubscribe)
        pendingSubmissionGameIds -= existingJoinedGame.gameId
        pendingAuthoritativeUpdates.remove(existingJoinedGame.gameId)
        remoteGameMirror.remove(existingJoinedGame.gameId)
        joinedGame = null
    }

    private fun latestActionIndex(joinedState: JoinedGameState): Int =
        joinedState.initialSteps.maxOf { step -> step.action.actionIndex }

    private fun applyAuthoritativeUpdate(
        gameId: String,
        update: PlayerGameUpdate,
        updateListener: PlayerUpdateListener,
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
        notifyTurnChanges(newSteps.map(GameViewStep::action))
        updateListener.update(filteredUpdate.playerId, filteredUpdate.steps)
    }

    private fun publishSteps(
        updateListener: PlayerUpdateListener,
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
            updateListener.update(update.playerId, update.steps)
        }
    }

    private fun notifyTurnChanges(actions: List<GameAction>) {
        actions
            .filterIsInstance<GameAction.EndTurn>()
            .forEach { action ->
                playerTurnListeners.forEach { listener ->
                    listener.onTurnChanged(action.nextPlayerId)
                }
            }
    }
}
