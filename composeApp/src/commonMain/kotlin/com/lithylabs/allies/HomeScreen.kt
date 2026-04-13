package com.lithylabs.allies

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*

@Composable
fun HomeScreen(
    playerCount: Int,
    soloAgainstAi: Boolean,
    onPlayerCountChange: (Int) -> Unit,
    onSoloAgainstAiChange: (Boolean) -> Unit,
    onStart: () -> Unit,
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
            ModeButton(
                label = "Pass and play",
                selected = !soloAgainstAi,
                onClick = { onSoloAgainstAiChange(false) },
            )
            ModeButton(
                label = "Solo vs AI",
                selected = soloAgainstAi,
                onClick = { onSoloAgainstAiChange(true) },
            )
        }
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
            text = if (soloAgainstAi) {
                "1 person, ${playerCount - 1} random AI"
            } else {
                "$playerCount people"
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = onStart) {
            Text("Start")
        }
    }
}

@Composable
private fun ModeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    if (selected) {
        OutlinedButton(onClick = onClick) {
            Text(label)
        }
    } else {
        FilledTonalButton(onClick = onClick) {
            Text(label)
        }
    }
}

@Composable
private fun PlayerCountButton(
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val modifier = Modifier.size(44.dp)
    if (selected) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(count.toString())
        }
    } else {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(count.toString())
        }
    }
}
