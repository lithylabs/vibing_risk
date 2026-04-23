package com.lithylabs.allies

import androidx.compose.ui.window.*
import com.lithylabs.allies.ui.*

private val appServices = createAppServices()

fun MainViewController() = ComposeUIViewController {
    App(appServices = appServices)
}
