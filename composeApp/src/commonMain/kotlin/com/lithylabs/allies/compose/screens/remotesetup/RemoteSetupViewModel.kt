package com.lithylabs.allies.compose.screens.remotesetup

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.local.*
import kotlinx.coroutines.*

class RemoteSetupViewModel(
    private val playerId: Int?,
    private val navController: AppNavController,
    private val remoteClientGameService: RemoteClientGameService,
) : ViewModel() {
    fun startRemote() {
        val resolvedPlayerId = playerId ?: return
        viewModelScope.launch {
            val gameId = remoteClientGameService.createGame(
                playerId = resolvedPlayerId,
                numberAis = 1,
            )
            navController.navGame(
                clientGameService = remoteClientGameService,
                gameId = gameId,
                playerIds = listOf(resolvedPlayerId),
            )
        }
    }
}
