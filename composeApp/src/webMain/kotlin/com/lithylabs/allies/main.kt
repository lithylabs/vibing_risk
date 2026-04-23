package com.lithylabs.allies

import androidx.compose.ui.*
import androidx.compose.ui.window.*
import com.lithylabs.allies.ui.*

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val appServices = AppServices()
    ComposeViewport {
        App(appServices = appServices)
    }
}
