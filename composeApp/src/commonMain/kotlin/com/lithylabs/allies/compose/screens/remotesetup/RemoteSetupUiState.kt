package com.lithylabs.allies.compose.screens.remotesetup

import com.lithylabs.allies.shared.service.*

data class RemoteSetupUiState(
    val isLoading: Boolean = true,
    val gameSetup: GameSetup? = null,
    val errorMessage: String? = null,
)
