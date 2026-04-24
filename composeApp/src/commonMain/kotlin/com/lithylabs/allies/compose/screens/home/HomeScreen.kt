package com.lithylabs.allies.compose.screens.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*

@Composable
fun HomeScreen(
    homeController: HomeController,
) {
    val playerCount by homeController.playerCount.collectAsState()
    val loginUiState by homeController.loginUiState.collectAsState()
    var showLoginDialog by remember { mutableStateOf(false) }
    var loginName by remember(loginUiState.username) { mutableStateOf(loginUiState.username.orEmpty()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer),
    ) {
        TextButton(
            onClick = {
                loginName = loginUiState.username.orEmpty()
                showLoginDialog = true
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp),
        ) {
            Text(
                text = loginUiState.label,
                textAlign = TextAlign.End,
            )
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = "Allies",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "Players",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                (GameLogic.MIN_PLAYERS..GameLogic.MAX_PLAYERS).forEach { count ->
                    PlayerCountButton(
                        count = count,
                        selected = count == playerCount,
                        onClick = { homeController.setPlayerCount(count) },
                    )
                }
            }
            Text(
                text = "1 person, ${playerCount - 1} random AI",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(onClick = homeController::startLocal) {
                    Text("Local")
                }
                Button(
                    onClick = homeController::startRemote,
                    enabled = loginUiState.remoteEnabled,
                ) {
                    Text("Remote Play")
                }
            }
            if (!loginUiState.remoteEnabled) {
                Text(
                    text = "Log in to start remote play",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (showLoginDialog) {
            AlertDialog(
                onDismissRequest = {
                    showLoginDialog = false
                },
                title = {
                    Text("Login")
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = loginName,
                            onValueChange = {
                                loginName = it
                            },
                            singleLine = true,
                            label = {
                                Text("Username")
                            },
                        )
                        loginUiState.errorMessage?.let { message ->
                            Text(
                                text = message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            homeController.login(loginName)
                        },
                        enabled = loginUiState.status != LoginStatus.LoggingIn,
                    ) {
                        Text(if (loginUiState.status == LoginStatus.LoggingIn) "Logging in..." else "Login")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showLoginDialog = false
                        },
                        enabled = loginUiState.status != LoginStatus.LoggingIn,
                    ) {
                        Text("Cancel")
                    }
                },
            )
        }
    }

    LaunchedEffect(loginUiState.status) {
        if (loginUiState.status == LoginStatus.LoggedIn) {
            showLoginDialog = false
        }
    }
}
