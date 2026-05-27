package com.lithylabs.allies.compose.screens.remotesetup

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.shared.service.*

@Composable
fun RemoteSetupScreen(
    loginUiState: LoginUiState,
    uiState: RemoteSetupUiState,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer),
    ) {
        TextButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp),
        ) {
            Text("Cancel")
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = "Remote Setup",
                style = MaterialTheme.typography.headlineMedium,
            )
            loginUiState.username?.let { username ->
                Text(
                    text = "Signed in as $username",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(
                text = "Auto-match briefing:",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "We are now sweeping the continent for up to six human commanders. If the waiting room ages past one minute, high command stops being picky. Four or five humans get a mostly civilized summit. Three humans get three AI interns wearing fake moustaches and trying very hard to look experienced.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator()
                }

                uiState.errorMessage != null -> {
                    Text(
                        text = uiState.errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }

                else -> {
                    val setup = uiState.gameSetup
                    val statusText = when (setup?.status) {
                        GameSetupStatus.Started -> "Match found. Rolling the tanks onto the map."
                        GameSetupStatus.Waiting, null -> "Searching for allies with questionable judgment..."
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    setup?.let {
                        Text(
                            text = "${it.players.size} of 6 humans currently assembled",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = it.players.joinToString { player -> player.name },
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
