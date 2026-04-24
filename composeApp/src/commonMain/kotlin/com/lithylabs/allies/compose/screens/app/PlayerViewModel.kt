package com.lithylabs.allies.compose.screens.app

import androidx.lifecycle.*
import com.lithylabs.allies.local.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class PlayerViewModel(
    private val remoteClientGameService: RemoteClientGameService,
) : ViewModel() {
    private val _loginUiState = MutableStateFlow(LoginUiState())
    val loginUiState: StateFlow<LoginUiState> = _loginUiState.asStateFlow()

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
