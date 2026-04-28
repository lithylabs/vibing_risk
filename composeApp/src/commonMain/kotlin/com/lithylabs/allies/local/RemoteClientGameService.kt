package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*

class RemoteClientGameService(
    private val clientEventBus: ClientEventBus,
    private val gameApi: GameApi,
) : ClientGameService {
    override val playerId: Int = -1

    private var joinedGame: JoinedGameConnection? = null
    private val remoteGameMirror = RemoteGameMirror()
    private val submitQueueMutex = Mutex()
    private val submitQueuesByGameId = mutableMapOf<String, RemoteSubmitQueue>()
    private val submitScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val playerTurnListeners = linkedSetOf<PlayerTurnListener>()
    private val gameNotificationListeners = linkedSetOf<GameNotificationListener>()

    override fun addPlayerTurnListener(listener: PlayerTurnListener): EventSubscription {
        playerTurnListeners += listener
        return EventSubscription { playerTurnListeners -= listener }
    }

    override fun addGameNotificationListener(listener: GameNotificationListener): EventSubscription {
        gameNotificationListeners += listener
        return EventSubscription { gameNotificationListeners -= listener }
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
            val queue = submitQueuesByGameId[gameId]
            if (queue?.isDraining == true) {
                queue.bufferedUpdates += update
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
        val optimisticUpdates = runCatching {
            remoteGameMirror.submitOptimisticAction(
                gameId = gameId,
                action = action,
                playerIds = joinedGame.playerIds,
            )
        }.getOrDefault(emptyList())
        publishUpdates(
            updateListener = joinedGame.updateListener,
            updates = optimisticUpdates,
        )
        val optimisticViewerStep = optimisticUpdates
            .firstOrNull { update -> update.playerId == action.playerId }
            ?.steps
            ?.singleOrNull()
        val queuedSubmit = QueuedSubmit(
            action = action,
            optimisticViewerStep = optimisticViewerStep,
            result = CompletableDeferred(),
        )

        val shouldDrain = submitQueueMutex.withLock {
            val queue = submitQueuesByGameId.getOrPut(gameId) { RemoteSubmitQueue() }
            queue.actions.addLast(queuedSubmit)
            if (queue.isDraining) {
                false
            } else {
                queue.isDraining = true
                true
            }
        }

        if (shouldDrain) {
            submitScope.launch {
                drainSubmitQueue(
                    gameId = gameId,
                    joinedGame = joinedGame,
                )
            }
        }
        return queuedSubmit.result.await().action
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
        submitQueuesByGameId.remove(existingJoinedGame.gameId)?.let { queue ->
            val error = CancellationException("Remote game ${existingJoinedGame.gameId} was left")
            while (queue.actions.isNotEmpty()) {
                queue.actions.removeFirst().result.completeExceptionally(error)
            }
            queue.bufferedUpdates.clear()
        }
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

    private fun publishUpdates(
        updateListener: PlayerUpdateListener,
        updates: List<PlayerGameUpdate>,
    ) {
        updates.forEach { update ->
            updateListener.update(update.playerId, update.steps)
        }
    }

    private suspend fun drainSubmitQueue(
        gameId: String,
        joinedGame: JoinedGameConnection,
    ) {
        while (true) {
            val queuedSubmit = submitQueueMutex.withLock {
                val queue = submitQueuesByGameId[gameId]
                val nextSubmit = queue?.actions?.removeFirstOrNull()
                if (nextSubmit == null) {
                    queue?.isDraining = false
                    return
                }
                nextSubmit
            }

            val shouldContinue = runCatching {
                submitQueuedAction(
                    gameId = gameId,
                    joinedGame = joinedGame,
                    queuedSubmit = queuedSubmit,
                )
            }.getOrElse { error ->
                queuedSubmit.result.completeExceptionally(error)
                failQueuedSubmissions(gameId, error)
                return
            }
            if (!shouldContinue) {
                return
            }
        }
    }

    private suspend fun submitQueuedAction(
        gameId: String,
        joinedGame: JoinedGameConnection,
        queuedSubmit: QueuedSubmit,
    ): Boolean {
        val authoritativeStep = gameApi.submitAction(
            gameId = gameId,
            viewerPlayerId = queuedSubmit.action.playerId,
            action = queuedSubmit.action,
        )
        notifyTurnChanges(listOf(authoritativeStep.action))
        val correctedUpdates = remoteGameMirror.reconcileSubmittedAction(
            gameId = gameId,
            playerId = queuedSubmit.action.playerId,
            authoritativeStep = authoritativeStep,
        )
        if (isServerMismatch(queuedSubmit.optimisticViewerStep, authoritativeStep)) {
            publishUpdates(
                updateListener = joinedGame.updateListener,
                updates = correctedUpdates,
            )
            discardQueuedSubmissionsAfterReset(gameId)
            notifyGame(STATE_RESET_NOTIFICATION)
            queuedSubmit.result.complete(authoritativeStep)
            return false
        }
        queuedSubmit.result.complete(authoritativeStep)
        flushBufferedUpdates(
            gameId = gameId,
            updateListener = joinedGame.updateListener,
        )
        return true
    }

    private suspend fun flushBufferedUpdates(
        gameId: String,
        updateListener: PlayerUpdateListener,
    ) {
        val bufferedUpdates = submitQueueMutex.withLock {
            submitQueuesByGameId[gameId]?.bufferedUpdates
                ?.takeIf { updates -> updates.isNotEmpty() }
                ?.toList()
                ?.also { submitQueuesByGameId[gameId]?.bufferedUpdates?.clear() }
                .orEmpty()
        }
        bufferedUpdates.forEach { update ->
            applyAuthoritativeUpdate(
                gameId = gameId,
                update = update,
                updateListener = updateListener,
            )
        }
    }

    private suspend fun failQueuedSubmissions(
        gameId: String,
        error: Throwable,
    ) {
        submitQueueMutex.withLock {
            val queue = submitQueuesByGameId[gameId] ?: return
            queue.isDraining = false
            queue.bufferedUpdates.clear()
            while (queue.actions.isNotEmpty()) {
                queue.actions.removeFirst().result.completeExceptionally(error)
            }
        }
    }

    private suspend fun discardQueuedSubmissionsAfterReset(gameId: String) {
        val error = CancellationException("Queued actions were discarded after server reset")
        submitQueueMutex.withLock {
            val queue = submitQueuesByGameId[gameId] ?: return
            queue.isDraining = false
            queue.bufferedUpdates.clear()
            while (queue.actions.isNotEmpty()) {
                queue.actions.removeFirst().result.completeExceptionally(error)
            }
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

    private fun notifyGame(message: String) {
        gameNotificationListeners.forEach { listener ->
            listener.onGameNotification(message)
        }
    }

    private fun isServerMismatch(
        optimisticStep: GameViewStep?,
        authoritativeStep: GameViewStep,
    ): Boolean {
        if (optimisticStep == null) {
            return false
        }
        return optimisticStep.action != authoritativeStep.action ||
            optimisticStep.view.comparableState() != authoritativeStep.view.comparableState()
    }

    private data class ComparableGameView(
        val map: Map<String, com.lithylabs.allies.shared.feature.game.domain.state.map.CountryView>,
        val turnIndex: Int,
        val roundNumber: Int,
        val currentPlayerId: Int,
        val phase: TurnPhase,
        val resources: Int,
        val resourceGain: Int,
        val nextCardTradeBonus: Int,
        val visibleCards: List<com.lithylabs.allies.shared.feature.game.domain.state.cards.RiskCard>,
        val nextActionIndex: Int,
        val hasFortifiedThisTurn: Boolean,
        val conqueredCountryThisTurn: Boolean,
    )

    private fun GameView.comparableState(): ComparableGameView =
        ComparableGameView(
            map = map,
            turnIndex = turnIndex,
            roundNumber = roundNumber,
            currentPlayerId = currentPlayerId,
            phase = phase,
            resources = resources,
            resourceGain = resourceGain,
            nextCardTradeBonus = nextCardTradeBonus,
            visibleCards = visibleCards,
            nextActionIndex = nextActionIndex,
            hasFortifiedThisTurn = hasFortifiedThisTurn,
            conqueredCountryThisTurn = conqueredCountryThisTurn,
        )

    private data class RemoteSubmitQueue(
        val actions: ArrayDeque<QueuedSubmit> = ArrayDeque(),
        val bufferedUpdates: MutableList<PlayerGameUpdate> = mutableListOf(),
        var isDraining: Boolean = false,
    )

    private data class QueuedSubmit(
        val action: GameAction,
        val optimisticViewerStep: GameViewStep?,
        val result: CompletableDeferred<GameViewStep>,
    )

    private companion object {
        const val STATE_RESET_NOTIFICATION =
            "State was reset because the server returned a different result. Pending local actions were discarded."
    }
}
