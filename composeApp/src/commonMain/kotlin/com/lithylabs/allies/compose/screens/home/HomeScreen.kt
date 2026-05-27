package com.lithylabs.allies.compose.screens.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.compose.screens.app.*

@Composable
fun HomeScreen(
    loginUiState: LoginUiState,
    onLogin: (String) -> Unit,
    onPlay: () -> Unit,
    onPlayRemote: () -> Unit,
) {
    var showLoginDialog by remember { mutableStateOf(false) }
    var loginName by remember(loginUiState.username) { mutableStateOf(loginUiState.username.orEmpty()) }
    val usernameFocusRequester = remember { FocusRequester() }
    val submitLogin = {
        if (loginUiState.status != LoginStatus.LoggingIn) {
            onLogin(loginName)
        }
    }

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
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = loginUiState.label,
                    textAlign = TextAlign.End,
                )
                if (loginUiState.status == LoginStatus.LoggedIn && loginUiState.playerId != null) {
                    Text(
                        text = loginUiState.playerId.takeLast(6),
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = "Vibing Risk",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "A turn-based strategy game inspired by classic world conquest, built for local play and online matches.",
                modifier = Modifier.widthIn(max = 420.dp),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(onClick = onPlay) {
                    Text("Play")
                }
                Button(
                    onClick = onPlayRemote,
                    enabled = loginUiState.remoteEnabled,
                ) {
                    Text("Play Remote")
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
                            modifier = Modifier.focusRequester(usernameFocusRequester),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    submitLogin()
                                },
                            ),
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
                        onClick = submitLogin,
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

    LaunchedEffect(showLoginDialog) {
        if (showLoginDialog) {
            usernameFocusRequester.requestFocus()
        }
    }
}
