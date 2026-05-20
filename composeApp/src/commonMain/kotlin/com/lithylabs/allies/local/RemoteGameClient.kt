package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*

/**
 * Network-backed [GameClient] for remote games.
 *
 * Authoritative gameplay runs on the server behind [GameApi]. This client owns optimistic previews,
 * submit queueing, remote update reconciliation, and UI event publication. Optimistic previews use
 * [GamePlayService.previewAction] so local prediction follows the same rule path without
 * persistence or AI continuation.
 */
class RemoteGameClient(
    private val clientEventBus: ClientEventBus,
    private val gameApi: GameApi,
    override val eventBus: GameEventBus = GameEventBus(),
) : GameClient {
    override val playerId: String = ""

    private val optimisticGamePlayService = GamePlayService(
        gameStore = InMemoryGameStore(),
        mapConfigForGame = { mapConfig ?: DefaultMapConfig.value },
    )
    private var joinedGame: JoinedGameConnection? = null
    private var clientViewList: GameViewList? = null
    private var mapConfig: MapConfig? = null
    private val submitQueueMutex = Mutex()
    private val submitQueuesByGameId = mutableMapOf<String, RemoteSubmitQueue>()
    private val submitScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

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
        playerId: String,
    ) {
        if (joinedGame?.gameId == gameId) {
            error("Remote joinGame can only be called once per remote game $gameId")
        }
        clearJoinedGame()
        val joinedState = gameApi.joinGame(
            gameId = gameId,
            playerId = playerId,
        )
        val viewList = GameViewList(joinedState.initialUpdate)
        clientViewList = viewList
        mapConfig = joinedState.mapConfig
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
            )
        }
        joinedGame = JoinedGameConnection(
            gameId = gameId,
            playerId = playerId,
            subscription = subscription,
        )
    }

    override fun gameViewList(playerId: String): GameViewList {
        val joinedGame = joinedGame
            ?: error("Player $playerId has not joined a remote game")
        if (joinedGame.playerId != playerId) {
            error("Remote game ${joinedGame.gameId} has no view list for player $playerId")
        }
        return requireClientViewList(joinedGame.gameId)
    }

    override fun mapConfig(playerId: String): MapConfig {
        gameViewList(playerId)
        return mapConfig ?: error("Player $playerId has not joined a remote game")
    }

    override fun actions(playerId: String): List<GameAction> =
        gameViewList(playerId).actions

    override fun authoritativeGameView(playerId: String): GameView =
        gameViewList(playerId).authoritativeGameView

    override fun getGameView(playerId: String, actionIndex: Int): GameView? =
        gameViewList(playerId).getGameView(actionIndex)

    override fun latestActionIndex(playerId: String): Int =
        gameViewList(playerId).latestActionIndex

    override fun viewChangedVersion(playerId: String): Int =
        gameViewList(playerId).viewsChangedVersion

    override suspend fun leaveGame(gameId: String, playerIds: List<String>) {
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
        clientActionIndexError(gameId, action)?.let { error ->
            val update = fetchRecoveryUpdate(
                gameId = gameId,
                playerId = joinedGame.playerId,
            )
            recoverToAuthoritative(
                gameId = gameId,
                playerId = joinedGame.playerId,
                update = update,
                message = error.message,
                errorCode = error.errorCode,
            )
            return update.actions.lastOrNull() ?: action
        }
        val optimisticStep = if (canResolveOptimistically(gameId, action)) {
            runCatching {
                submitOptimisticAction(
                    gameId = gameId,
                    playerId = joinedGame.playerId,
                    action = action,
                )
            }.getOrElse { error ->
                // TODO Error Handling: surface optimistic processing failures to the UI.
                println("Remote optimistic action failed for game $gameId action $action")
                error.printStackTrace()
                null
            }
        } else {
            null
        }
        if (optimisticStep != null) {
            publishViewListChanged(gameId = gameId, playerId = joinedGame.playerId)
        }
        val completion = CompletableDeferred<GameAction?>()
        val queuedSubmit = QueuedSubmit(
            action = action,
            optimisticViewerStep = optimisticStep,
            completion = completion,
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
        return optimisticStep?.action ?: completion.await() ?: action
    }

    private data class JoinedGameConnection(
        val gameId: String,
        val playerId: String,
        val subscription: EventSubscription,
    )

    private fun clearJoinedGame() {
        val existingJoinedGame = joinedGame ?: return
        existingJoinedGame.subscription.unsubscribe()
        submitQueuesByGameId.remove(existingJoinedGame.gameId)?.let { queue ->
            while (queue.actions.isNotEmpty()) {
                queue.actions.removeFirst()
            }
            queue.bufferedUpdates.clear()
        }
        clientViewList = null
        mapConfig = null
        joinedGame = null
    }

    private fun latestActionIndex(joinedState: JoinedGameState): Int =
        joinedState.initialUpdate.actions.maxOf(GameAction::actionIndex)

    private fun applyAuthoritativeUpdate(
        gameId: String,
        update: PlayerGameUpdate,
    ) {
        printlnReceived(update.actions)
        if (update.actions.isEmpty()) {
            return
        }
        val changed = runCatching {
            requireClientViewList(gameId).reconcileAuthoritative(update)
        }.getOrElse { error ->
            resetFromReconcileFailure(
                gameId = gameId,
                playerId = update.playerId,
                update = update,
                error = error,
            )
            return
        }
        if (changed) {
            notifyTurnChanges(update.actions)
            publishViewListChanged(gameId = gameId, playerId = update.playerId)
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
                // TODO Error Handling: surface remote submit queue failures to the UI.
                println("Remote submit queue failed for game $gameId action ${queuedSubmit.action}")
                error.printStackTrace()
                queuedSubmit.completion.completeExceptionally(error)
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
        println("Sent ${queuedSubmit.action.actionIndex}.")
        val submitResult = gameApi.submitAction(
            gameId = gameId,
            viewerPlayerId = queuedSubmit.action.playerId,
            action = queuedSubmit.action,
        )
        val authoritativeUpdate = submitResult.update
        printlnReceived(authoritativeUpdate.actions)
        val shouldReset = submitResult.rejected
        val shouldContinue = if (shouldReset) {
            val resetReason = submitResult.errorMessage ?: SERVER_MISMATCH_MESSAGE
            println("Resetting ${queuedSubmit.action.actionIndex}: $resetReason")
            recoverToAuthoritative(
                gameId = gameId,
                playerId = joinedGame.playerId,
                update = authoritativeUpdate,
                queuedSubmit = queuedSubmit,
                message = resetReason,
                errorCode = submitResult.errorCode,
            )
        } else {
            val changed = runCatching {
                requireClientViewList(gameId).reconcileAuthoritative(authoritativeUpdate)
            }.getOrElse { error ->
                recoverToAuthoritative(
                    gameId = gameId,
                    playerId = joinedGame.playerId,
                    update = authoritativeUpdate,
                    queuedSubmit = queuedSubmit,
                    message = error.message ?: SERVER_MISMATCH_MESSAGE,
                    errorCode = null,
                )
                return false
            }
            if (changed) {
                notifyTurnChanges(authoritativeUpdate.actions)
                publishViewListChanged(gameId = gameId, playerId = joinedGame.playerId)
            }
            queuedSubmit.completion.complete(authoritativeUpdate.actions.lastOrNull())
            flushBufferedUpdates(gameId = gameId)
            true
        }
        return shouldContinue
    }

    private suspend fun recoverToAuthoritative(
        gameId: String,
        playerId: String,
        update: PlayerGameUpdate,
        message: String,
        errorCode: String?,
        queuedSubmit: QueuedSubmit? = null,
    ): Boolean {
        requireClientViewList(gameId).reset(update)
        recoverSubmittedPlayer(
            gameId = gameId,
            playerId = playerId,
            message = message,
            errorCode = errorCode,
        )
        queuedSubmit?.completion?.complete(update.actions.lastOrNull())
        discardQueuedSubmissionsAfterReset(gameId)
        return false
    }

    private suspend fun fetchRecoveryUpdate(
        gameId: String,
        playerId: String,
    ): PlayerGameUpdate {
        val viewList = requireClientViewList(gameId)
        val afterActionIndex = maxOf(-1, viewList.authoritativeActionIndex - 1)
        return gameApi.getGameUpdates(
            gameId = gameId,
            playerId = playerId,
            afterActionIndex = afterActionIndex,
        )
    }

    private suspend fun flushBufferedUpdates(gameId: String) {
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
            )
        }
    }

    private suspend fun failQueuedSubmissions(
        gameId: String,
        cause: Throwable,
    ) {
        submitQueueMutex.withLock {
            val queue = submitQueuesByGameId[gameId] ?: return
            queue.isDraining = false
            queue.bufferedUpdates.clear()
            while (queue.actions.isNotEmpty()) {
                queue.actions.removeFirst().completion.completeExceptionally(cause)
            }
        }
    }

    private suspend fun discardQueuedSubmissionsAfterReset(gameId: String) {
        submitQueueMutex.withLock {
            val queue = submitQueuesByGameId[gameId] ?: return
            queue.isDraining = false
            queue.bufferedUpdates.clear()
            while (queue.actions.isNotEmpty()) {
                queue.actions.removeFirst()
            }
        }
    }

    private fun recoverSubmittedPlayer(
        gameId: String,
        playerId: String,
        message: String,
        errorCode: String?,
    ) {
        val viewList = requireClientViewList(gameId)
        eventBus.publish(
            PlayerUpdateEvent(
                playerId = playerId,
                latestActionIndex = viewList.latestActionIndex,
                viewsChangedVersion = viewList.viewsChangedVersion,
                isReset = true,
                message = message,
                errorCode = errorCode,
            )
        )
    }

    private fun resetFromReconcileFailure(
        gameId: String,
        playerId: String,
        update: PlayerGameUpdate,
        error: Throwable,
    ) {
        submitScope.launch {
            recoverToAuthoritative(
                gameId = gameId,
                playerId = playerId,
                message = error.message ?: SERVER_MISMATCH_MESSAGE,
                errorCode = null,
                update = update,
            )
        }
    }

    private fun notifyTurnChanges(actions: List<GameAction>) {
        actions
            .filterIsInstance<GameAction.EndTurn>()
            .forEach { action ->
                eventBus.publish(TurnChangedEvent(action.nextPlayerId))
            }
    }

    private fun canResolveOptimistically(
        gameId: String,
        action: GameAction,
    ): Boolean {
        if (action is GameAction.EndTurn) {
            return false
        }
        if (action !is GameAction.AttackCountry) {
            return true
        }
        val view = requireClientViewList(gameId).authoritativeGameView
        val defenderPlayerId = view.map[action.defenderCountry]?.ownerId ?: return true
        val defenderCountryCount = view.map.values.count { country -> country.ownerId == defenderPlayerId }
        val defenderCardCount = view.playerById[defenderPlayerId]?.cardCount ?: 0
        return defenderCountryCount > 1 || defenderCardCount == 0
    }

    private fun submitOptimisticAction(
        gameId: String,
        playerId: String,
        action: GameAction,
    ): GameViewStep {
        val viewList = requireClientViewList(gameId)
        val latestAction = viewList.actions.lastOrNull()
            ?: error("Remote game $gameId has no client actions")
        val latestView = viewList.authoritativeGameView
        val resolvedMapConfig = mapConfig
            ?: error("Remote game $gameId has no map config")
        val optimisticAction = optimisticGamePlayService.previewAction(
            currentGameState = GameProjector.projectOptimisticState(latestView, viewerPlayerId = playerId),
            previousAction = latestAction,
            mapConfig = resolvedMapConfig,
            gameId = gameId,
            action = action,
        )
        val optimisticStep = optimisticAction.toGameStep()
        val viewerStep = GameProjector.projectSteps(listOf(optimisticStep), playerId).single()
        viewList.appendOptimisticView(viewerStep)
        return viewerStep
    }

    private fun clientActionIndexError(
        gameId: String,
        action: GameAction,
    ): RemoteRecoveryError? {
        val expectedActionIndex = requireClientViewList(gameId).authoritativeGameView.nextActionIndex
        if (action.actionIndex == expectedActionIndex) {
            return null
        }
        val params = mapOf(
            "expected" to expectedActionIndex.toString(),
            "received" to action.actionIndex.toString(),
        )
        return RemoteRecoveryError(
            message = ErrorCode.GAME_INVALID_ACTION_INDEX.renderMessage(params),
            errorCode = ErrorCode.GAME_INVALID_ACTION_INDEX.code,
        )
    }

    private fun publishViewListChanged(
        gameId: String,
        playerId: String,
    ) {
        val viewList = requireClientViewList(gameId)
        eventBus.publish(
            PlayerUpdateEvent(
                playerId = playerId,
                latestActionIndex = viewList.latestActionIndex,
                viewsChangedVersion = viewList.viewsChangedVersion,
            )
        )
    }

    private fun requireClientViewList(gameId: String): GameViewList =
        clientViewList ?: error("Remote game $gameId has no client view list")

    private val GameViewList.authoritativeActionIndex: Int
        get() = optimisticFromActionIndex?.minus(1) ?: latestActionIndex

    private data class RemoteSubmitQueue(
        val actions: ArrayDeque<QueuedSubmit> = ArrayDeque(),
        val bufferedUpdates: MutableList<PlayerGameUpdate> = mutableListOf(),
        var isDraining: Boolean = false,
    )

    private data class RemoteRecoveryError(
        val message: String,
        val errorCode: String?,
    )

    private fun printlnReceived(actions: List<GameAction>) {
        if (actions.isEmpty()) {
            return
        }
        val sortedActionIndexes = actions.map(GameAction::actionIndex).sorted()
        val firstActionIndex = sortedActionIndexes.first()
        val lastActionIndex = sortedActionIndexes.last()
        if (firstActionIndex == lastActionIndex) {
            println("Received $firstActionIndex.")
        } else {
            println("Received $firstActionIndex-$lastActionIndex.")
        }
    }

    private fun AppliedGameAction.toGameStep(): GameStep =
        GameStep(
            action = action,
            gameState = gameState,
        )

    private data class QueuedSubmit(
        val action: GameAction,
        val optimisticViewerStep: GameViewStep?,
        val completion: CompletableDeferred<GameAction?>,
    )

    private companion object {
        const val SERVER_MISMATCH_MESSAGE =
            "The server returned a different result. Your game state was refreshed."
    }
}
