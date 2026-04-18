package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.host.store.*

data class CreateGameResult(
    val gameId: String,
    val localPlayerId: Int,
    val game: StoredGame,
)
