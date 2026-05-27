package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Projects authoritative game state into player-visible views.
 *
 * Projection is viewer-dependent: private card contents are only exposed to the viewing player,
 * while other players are represented by card counts.
 */
object GameProjector {
    fun projectCurrentState(gameState: GameState): GameState = gameState

    fun projectView(
        gameState: GameState,
        viewerPlayerId: String,
    ): GameView =
        GameView(
            players = gameState.players.map { player ->
                PlayerView(
                    id = player.id,
                    colorPaletteIndex = player.colorPaletteIndex,
                    controller = player.controller,
                    cardCount = player.cards.size,
                    name = player.name,
                )
            },
            map = gameState.map.mapValues { (_, country) ->
                CountryView(
                    ownerId = country.ownerId,
                    troopCount = country.troopCount,
                    draftedTroops = country.draftedTroops,
                )
            },
            turnIndex = gameState.turnIndex,
            roundNumber = gameState.roundNumber,
            currentPlayerId = gameState.currentPlayerId,
            viewerPlayerId = viewerPlayerId,
            phase = gameState.phase,
            resources = gameState.playerResources,
            resourceGain = gameState.playerResourceGain,
            nextCardTradeBonus = gameState.nextCardTradeBonus,
            visibleCards = gameState.player(viewerPlayerId).cards,
            nextActionIndex = gameState.nextActionIndex,
            hasFortifiedThisTurn = gameState.playerFortified,
            conqueredCountryThisTurn = gameState.playerConquered,
        )

    fun projectStep(
        step: GameStep,
        viewerPlayerId: String,
    ): GameViewStep =
        GameViewStep(
            action = step.action,
            view = projectView(step.gameState, viewerPlayerId),
        )

    fun projectSteps(
        steps: List<GameStep>,
        viewerPlayerId: String,
    ): List<GameViewStep> =
        steps.map { step -> projectStep(step, viewerPlayerId) }

    fun projectPlayerUpdates(
        steps: List<GameStep>,
        playerIds: List<String>,
    ): List<PlayerGameUpdate> =
        playerIds.map { playerId ->
            PlayerGameUpdate(
                playerId = playerId,
                latestGameView = projectView(steps.last().gameState, playerId),
                actions = steps.map { step -> step.action },
            )
        }.filter { update -> update.actions.isNotEmpty() }

    fun projectOptimisticState(
        gameView: GameView,
        viewerPlayerId: String = gameView.viewerPlayerId,
    ): GameState =
        GameState(
            players = gameView.players.map { player ->
                PlayerState(
                    id = player.id,
                    colorPaletteIndex = player.colorPaletteIndex,
                    name = player.name,
                    controller = player.controller,
                    cards = if (player.id == viewerPlayerId) {
                        gameView.visibleCards
                    } else {
                        unknownCards(player)
                    },
                )
            },
            map = gameView.map.mapValues { (_, country) ->
                CountryState(
                    ownerId = country.ownerId,
                    troopCount = country.troopCount,
                    draftedTroops = country.draftedTroops,
                )
            },
            turnIndex = gameView.turnIndex,
            roundNumber = gameView.roundNumber,
            currentPlayerId = gameView.currentPlayerId,
            phase = gameView.phase,
            playerResources = gameView.resources,
            playerResourceGain = gameView.resourceGain,
            nextCardTradeBonus = gameView.nextCardTradeBonus,
            nextActionIndex = gameView.nextActionIndex,
            playerFortified = gameView.hasFortifiedThisTurn,
            playerConquered = gameView.conqueredCountryThisTurn,
        )

    private fun unknownCards(player: PlayerView): List<RiskCard> =
        List(player.cardCount) { index ->
            RiskCard(
                id = "unknown:${player.id}:$index",
                symbol = RiskCardSymbol.Wild,
            )
        }
}
