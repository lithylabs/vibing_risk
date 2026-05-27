package com.lithylabs.allies

import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.*
import com.lithylabs.allies.compose.screens.app.*

class MainActivity : ComponentActivity() {
    private val appServices = createAppServices()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            App(appServices = appServices)
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App(appServices = createAppServices())
}
