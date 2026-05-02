package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

fun GameView.toOptimisticGameState(
    viewerPlayerId: String = currentPlayerId,
): GameState =
    GameState(
        players = players.map { player ->
            PlayerState(
                id = player.id,
                colorPaletteIndex = player.colorPaletteIndex,
                name = player.name,
                controller = player.controller,
                cards = if (player.id == viewerPlayerId) {
                    visibleCards
                } else {
                    unknownCards(player)
                },
            )
        },
        map = map.mapValues { (_, country) ->
            CountryState(
                ownerId = country.ownerId,
                troopCount = country.troopCount,
                draftedTroops = country.draftedTroops,
            )
        },
        turnIndex = turnIndex,
        roundNumber = roundNumber,
        currentPlayerId = currentPlayerId,
        phase = phase,
        playerResources = resources,
        playerResourceGain = resourceGain,
        nextCardTradeBonus = nextCardTradeBonus,
        nextActionIndex = nextActionIndex,
        playerFortified = hasFortifiedThisTurn,
        playerConquered = conqueredCountryThisTurn,
    )

private fun unknownCards(player: PlayerView): List<RiskCard> =
    List(player.cardCount) { index ->
        RiskCard(
            id = "unknown:${player.id}:$index",
            symbol = RiskCardSymbol.Wild,
        )
    }
