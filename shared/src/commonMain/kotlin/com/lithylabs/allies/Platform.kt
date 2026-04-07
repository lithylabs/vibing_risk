package com.lithylabs.allies

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform