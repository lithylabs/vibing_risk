package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

fun GameView.toOptimisticGameState(
    viewerPlayerId: Int = currentPlayerId,
): GameState =
    GameState(
        players = players.associate { player ->
            player.id to PlayerState(
                id = player.id,
                colorPaletteIndex = player.colorPaletteIndex,
                controller = when (player.playerType) {
                    PlayerType.Human -> PlayerController.Human
                    PlayerType.AI -> PlayerController.RandomAi
                },
            )
        },
        playerOrder = players.map(PlayerView::id),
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
        resources = resources,
        resourceGain = resourceGain,
        cardHands = players.associate { player ->
            player.id to if (player.id == viewerPlayerId) {
                visibleCards
            } else {
                unknownCards(player)
            }
        },
        nextCardTradeBonus = nextCardTradeBonus,
        nextActionIndex = nextActionIndex,
        hasFortifiedThisTurn = hasFortifiedThisTurn,
        conqueredCountryThisTurn = conqueredCountryThisTurn,
    )

private fun unknownCards(player: PlayerView): List<RiskCard> =
    List(player.cardCount) { index ->
        RiskCard(
            id = "unknown:${player.id}:$index",
            symbol = RiskCardSymbol.Wild,
        )
    }
