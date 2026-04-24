package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

class PollingServerEventBus : ServerEventBus {
    private val eventsByGameId = mutableMapOf<String, MutableMap<Int, MutableList<GameViewStep>>>()

    override fun publishToGame(
        gameId: String,
        updates: List<PlayerGameUpdate>,
    ) {
        val gameEvents = eventsByGameId.getOrPut(gameId) { mutableMapOf() }
        updates.forEach { update ->
            gameEvents.getOrPut(update.playerId) { mutableListOf() }.addAll(update.steps)
        }
    }

    fun getEvents(
        gameId: String,
        playerId: Int,
    ): List<GameViewStep> {
        val playerEvents = eventsByGameId[gameId]?.get(playerId) ?: return emptyList()
        if (playerEvents.isEmpty()) {
            return emptyList()
        }
        val drainedEvents = playerEvents.toList()
        playerEvents.clear()
        if (eventsByGameId[gameId]?.get(playerId).isNullOrEmpty()) {
            eventsByGameId[gameId]?.remove(playerId)
        }
        if (eventsByGameId[gameId].isNullOrEmpty()) {
            eventsByGameId.remove(gameId)
        }
        return drainedEvents
    }
}
