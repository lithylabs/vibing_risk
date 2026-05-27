package com.lithylabs.allies

interface GameRequestLogger {
    fun info(message: String)
    fun warn(message: String)
    fun error(message: String, error: Throwable? = null)
}

