package com.lithylabs.allies.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.*
import kotlin.math.*

@Composable
internal fun TroopSliderOverlay(
    state: ClientTroopSlider,
    modifier: Modifier = Modifier,
    onValueChange: (Int) -> Unit,
    onDefaultClick: (() -> Unit)? = null,
    onPrimaryAction: (() -> Unit)? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .padding(12.dp)
            .widthIn(min = 320.dp, max = 520.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.label,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = state.value.toString(),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (state.max > state.min) {
                Slider(
                    value = state.value.toFloat(),
                    onValueChange = { value -> onValueChange(value.roundToInt().coerceIn(state.min, state.max)) },
                    valueRange = state.min.toFloat()..state.max.toFloat(),
                    steps = maxOf(0, state.max - state.min - 1),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SliderQuickButton(label = "Min", value = state.min, state = state, onValueChange = onValueChange)
                SliderQuickButton(label = "25%", value = percentValue(state, 0.25f), state = state, onValueChange = onValueChange)
                SliderQuickButton(label = "50%", value = percentValue(state, 0.50f), state = state, onValueChange = onValueChange)
                SliderQuickButton(label = "75%", value = percentValue(state, 0.75f), state = state, onValueChange = onValueChange)
                SliderQuickButton(label = "Max", value = state.max, state = state, onValueChange = onValueChange)
            }
            if (state.defaultClickValue != null && onDefaultClick != null) {
                OutlinedButton(
                    onClick = onDefaultClick,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Default click: ${state.defaultClickValue}")
                }
            }
            if (state.primaryActionLabel != null || state.secondaryActionLabel != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.secondaryActionLabel != null && onSecondaryAction != null) {
                        OutlinedButton(
                            onClick = onSecondaryAction,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(state.secondaryActionLabel)
                        }
                    }
                    if (state.primaryActionLabel != null && onPrimaryAction != null) {
                        Button(
                            onClick = onPrimaryAction,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(state.primaryActionLabel)
                        }
                    }
                }
            }
        }
    }
}

private fun percentValue(
    state: ClientTroopSlider,
    percent: Float,
): Int = (state.max * percent).roundToInt().coerceIn(state.min, state.max)
