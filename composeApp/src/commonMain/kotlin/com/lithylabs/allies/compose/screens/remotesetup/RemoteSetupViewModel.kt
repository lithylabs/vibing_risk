package com.lithylabs.allies.compose.screens.remotesetup

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.seconds

class RemoteSetupViewModel(
    private val playerId: String?,
    private val navController: AppNavController,
    private val remoteClientGameService: RemoteClientGameService,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RemoteSetupUiState())
    val uiState: StateFlow<RemoteSetupUiState> = _uiState.asStateFlow()
    private var pollJob: Job? = null

    fun ensureRemotePlayStarted() {
        val resolvedPlayerId = playerId ?: return
        if (pollJob != null || uiState.value.gameSetup != null) {
            return
        }
        pollJob = viewModelScope.launch {
            runCatching {
                remoteClientGameService.playRemote(playerId = resolvedPlayerId)
            }.onSuccess { setup ->
                _uiState.value = RemoteSetupUiState(
                    isLoading = false,
                    gameSetup = setup,
                )
                pollUntilStarted(setup.id, resolvedPlayerId)
            }.onFailure { error ->
                _uiState.value = RemoteSetupUiState(
                    isLoading = false,
                    errorMessage = error.message ?: "Remote play failed",
                )
            }
        }
    }

    fun cancelAndExit() {
        val resolvedPlayerId = playerId
        val setup = uiState.value.gameSetup
        pollJob?.cancel()
        pollJob = null
        viewModelScope.launch {
            if (resolvedPlayerId != null && setup?.status == GameSetupStatus.Waiting) {
                runCatching {
                    remoteClientGameService.playCancel(
                        setupId = setup.id,
                        playerId = resolvedPlayerId,
                    )
                }
            }
            navController.navHome()
        }
    }

    private suspend fun pollUntilStarted(
        setupId: String,
        resolvedPlayerId: String,
    ) {
        while (currentCoroutineContext().isActive) {
            val setup = remoteClientGameService.checkRemotePlayStatus(
                setupId = setupId,
                playerId = resolvedPlayerId,
            )
            _uiState.value = RemoteSetupUiState(
                isLoading = false,
                gameSetup = setup,
            )
            val startedGameId = setup.startedGameId
            if (setup.status == GameSetupStatus.Started && startedGameId != null) {
                val resolvedGamePlayerId = setup.gamePlayerAssignments[resolvedPlayerId]
                    ?: error("Missing game player assignment for player $resolvedPlayerId")
                navController.navGame(
                    clientGameService = remoteClientGameService,
                    gameId = startedGameId,
                    playerIds = listOf(resolvedGamePlayerId),
                )
                return
            }
            delay(2.seconds)
        }
    }

    override fun onCleared() {
        pollJob?.cancel()
    }
}
