package com.lithylabs.allies.compose.screens.remotesetup

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.compose.screens.app.*

@Composable
fun RemoteSetupScreen(
    loginUiState: LoginUiState,
    onBack: () -> Unit,
    onStart: () -> Unit,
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
            Text("Back")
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
                text = "We will search the known world for other human commanders for up to one minute. If the taverns are empty and the trumpets go unanswered, we will quietly promote a pack of AI interns to full generals and insist this was always the plan.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Current beta shortcut: the big button below still launches remote play immediately while the matchmaker practices looking busy.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onStart) {
                Text("Start Remote Game")
            }
        }
    }
}
