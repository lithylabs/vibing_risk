package com.lithylabs.allies.compose.screens.home

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class HomeController(
    private val localPlayerId: Int,
    private val navController: AppNavController,
    private val localClientGameService: LocalClientGameService,
    private val remoteClientGameService: RemoteClientGameService,
) : ViewModel() {
    private val _playerCount = MutableStateFlow(GameLogic.DEFAULT_PLAYER_IDS.size)
    val playerCount: StateFlow<Int> = _playerCount.asStateFlow()

    private val _loginUiState = MutableStateFlow(LoginUiState())
    val loginUiState: StateFlow<LoginUiState> = _loginUiState.asStateFlow()

    fun setPlayerCount(playerCount: Int) {
        _playerCount.value = playerCount
    }

    fun startLocal() {
        val resolvedPlayerCount = playerCount.value
        viewModelScope.launch {
            val gameId = localClientGameService.createGame(
                playerId = localPlayerId,
                numberAis = (resolvedPlayerCount - 1).coerceAtLeast(0),
            )
            navController.navGame(
                clientGameService = localClientGameService,
                gameId = gameId,
                playerIds = listOf(localPlayerId),
            )
        }
    }

    fun startRemote() {
        val playerId = loginUiState.value.playerId ?: return
        val resolvedPlayerCount = playerCount.value
        viewModelScope.launch {
            val gameId = remoteClientGameService.createGame(
                playerId = playerId,
                numberAis = (resolvedPlayerCount - 1).coerceAtLeast(1),
            )
            navController.navGame(
                clientGameService = remoteClientGameService,
                gameId = gameId,
                playerIds = listOf(playerId),
            )
        }
    }

    fun login(username: String) {
        val trimmedUsername = username.trim()
        if (trimmedUsername.isEmpty()) {
            _loginUiState.value = LoginUiState(
                status = LoginStatus.Error,
                errorMessage = "Username is required",
            )
            return
        }

        _loginUiState.value = LoginUiState(
            username = trimmedUsername,
            status = LoginStatus.LoggingIn,
        )

        viewModelScope.launch {
            runCatching {
                remoteClientGameService.login(trimmedUsername)
            }.onSuccess { playerId ->
                _loginUiState.value = LoginUiState(
                    username = trimmedUsername,
                    playerId = playerId,
                    status = LoginStatus.LoggedIn,
                )
            }.onFailure { error ->
                _loginUiState.value = LoginUiState(
                    username = trimmedUsername,
                    status = LoginStatus.Error,
                    errorMessage = error.message ?: "Login failed",
                )
            }
        }
    }
}
