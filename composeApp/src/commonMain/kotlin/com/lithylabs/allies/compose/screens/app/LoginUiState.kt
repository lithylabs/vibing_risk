package com.lithylabs.allies.compose.screens.app

data class LoginUiState(
    val username: String? = null,
    val playerId: String? = null,
    val status: LoginStatus = LoginStatus.LoggedOut,
    val errorMessage: String? = null,
) {
    val label: String
        get() = if (status == LoginStatus.LoggedIn && username != null && playerId != null) {
            username
        } else {
            "Login"
        }

    val remoteEnabled: Boolean
        get() = status == LoginStatus.LoggedIn && playerId != null
}

enum class LoginStatus {
    LoggedOut,
    LoggingIn,
    LoggedIn,
    Error,
}
