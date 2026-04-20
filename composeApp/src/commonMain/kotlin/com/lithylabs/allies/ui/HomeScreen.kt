package com.lithylabs.allies.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*

@Composable
fun HomeScreen(
    playerCount: Int,
    onPlayerCountChange: (Int) -> Unit,
    onStartLocal: () -> Unit,
    onStartRemote: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer),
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
                    onClick = { onPlayerCountChange(count) },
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
            Button(onClick = onStartLocal) {
                Text("Local")
            }
            Button(onClick = onStartRemote) {
                Text("Remote Play")
            }
        }
    }
}
