package com.lithylabs.allies.local.eventbus

data class PlayerUpdateEvent(
    val playerId: String,
    val latestActionIndex: Int,
    val viewsChangedVersion: Int,
    val isReset: Boolean = false,
    val message: String? = null,
    val errorCode: String? = null,
) : GameEvent
