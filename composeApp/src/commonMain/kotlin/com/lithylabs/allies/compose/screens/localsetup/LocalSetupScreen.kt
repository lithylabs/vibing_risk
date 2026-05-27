package com.lithylabs.allies.compose.screens.localsetup

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*

@Composable
fun LocalSetupScreen(
    playerCount: Int,
    onBack: () -> Unit,
    onPlayerCountChange: (Int) -> Unit,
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
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = "Local Setup",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "Choose how many AI generals you would like to blame later.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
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
                        onClick = { onPlayerCountChange(count) },
                    )
                }
            }
            Text(
                text = "1 person, ${playerCount - 1} random AI",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onStart) {
                Text("Start Local Game")
            }
        }
    }
}
