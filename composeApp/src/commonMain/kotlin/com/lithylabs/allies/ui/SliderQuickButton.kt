package com.lithylabs.allies.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.*

@Composable
internal fun SliderQuickButton(
    label: String,
    value: Int,
    state: ClientTroopSlider,
    onValueChange: (Int) -> Unit,
) {
    OutlinedButton(
        onClick = { onValueChange(value.coerceIn(state.min, state.max)) },
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        modifier = Modifier.height(32.dp),
    ) {
        Text(label)
    }
}
