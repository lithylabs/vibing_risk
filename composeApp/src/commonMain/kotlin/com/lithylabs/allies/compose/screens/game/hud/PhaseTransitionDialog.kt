package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.coroutines.*
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun PhaseTransitionDialog(
    targetPhase: TurnPhase,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var actionsEnabled by remember(targetPhase) { mutableStateOf(false) }

    LaunchedEffect(targetPhase) {
        delay(500.milliseconds)
        actionsEnabled = true
    }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Move to ${targetPhase.name} phase?") },
        text = { Text("Do you want to move to ${targetPhase.name} phase?") },
        confirmButton = {
            TextButton(
                enabled = actionsEnabled,
                onClick = onConfirm,
            ) {
                Text("Yes")
            }
        },
        dismissButton = {
            TextButton(
                enabled = actionsEnabled,
                onClick = onDismiss,
            ) {
                Text("No")
            }
        },
    )
}
