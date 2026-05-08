package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

@Composable
internal fun PhaseTransitionDialog(
    targetPhase: TurnPhase,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to ${targetPhase.name} phase?") },
        text = { Text("Do you want to move to ${targetPhase.name} phase?") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Yes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("No")
            }
        },
    )
}
