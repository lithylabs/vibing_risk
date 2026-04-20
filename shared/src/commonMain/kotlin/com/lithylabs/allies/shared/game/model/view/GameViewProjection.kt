package com.lithylabs.allies.shared.game.model.view

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

fun GameState.toView(viewerPlayerId: Int): GameView =
    GameView(
        players = playerOrder.map { playerId ->
            val player = players.getValue(playerId)
            PlayerView(
                id = player.id,
                colorPaletteIndex = player.colorPaletteIndex,
                playerType = player.playerType,
                cardCount = cardHands[playerId].orEmpty().size,
            )
        },
        map = map.mapValues { (_, country) ->
            CountryView(
                ownerId = country.ownerId,
                troopCount = country.troopCount,
            )
        },
        turnIndex = turnIndex,
        roundNumber = roundNumber,
        currentPlayerId = currentPlayerId,
        phase = phase,
        resources = resources,
        resourceGain = resourceGain,
        nextCardTradeBonus = nextCardTradeBonus,
        visibleCards = cardHands[viewerPlayerId].orEmpty(),
    )
