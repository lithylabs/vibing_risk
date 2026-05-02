package com.lithylabs.allies.compose.screens.localsetup

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class LocalSetupViewModel(
    private val localPlayerId: String,
    private val navController: AppNavController,
    private val localClientGameService: LocalClientGameService,
) : ViewModel() {
    private val _playerCount = MutableStateFlow(GameLogic.DEFAULT_PLAYER_IDS.size)
    val playerCount: StateFlow<Int> = _playerCount.asStateFlow()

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
}
