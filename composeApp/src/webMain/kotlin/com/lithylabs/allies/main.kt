package com.lithylabs.allies

import androidx.compose.ui.*
import androidx.compose.ui.window.*
import com.lithylabs.allies.compose.screens.app.*

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val appServices = createAppServices()
    ComposeViewport {
        App(appServices = appServices)
    }
}
