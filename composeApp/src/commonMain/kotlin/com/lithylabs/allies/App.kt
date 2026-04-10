package com.lithylabs.allies

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview

@Composable
@Preview
fun App() {
    MaterialTheme {
        var screen by remember { mutableStateOf(AppScreen.HOME) }
        when (screen) {
            AppScreen.HOME -> HomeScreen(onStart = { screen = AppScreen.GAME })
            AppScreen.GAME -> GameScreen()
        }
    }
}
