package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*

object GameActionApplier {
    private const val TRADED_CARD_COUNTRY_TROOP_BONUS = 2

    private data class AttackMove(
        val remainingTroops: Int,
        val movedTroops: Int,
    )

    fun applyAction(
        gameState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
    ): GameState {
        val appliedState = when (action) {
            is GameAction.StartGame -> gameState

            is GameAction.AdjustDraftTroops -> gameState.copy(
                map = updateStateCountry(gameState.map, action.country) {
                    it.copy(
                        troopCount = it.troopCount + action.numberTroops,
                        draftedTroops = it.draftedTroops + action.numberTroops,
                    )
                },
                playerResources = gameState.playerResources - action.numberTroops,
            )

            is GameAction.TargetCountry -> gameState

            is GameAction.AttackCountry -> applyConquestCardTransfer(
                gameState = applyAttackCountryResult(gameState, action),
                action = action,
            )

            is GameAction.AdjustAttackMove -> gameState.copy(
                map = updateStateCountry(
                    countries = updateStateCountry(gameState.map, action.attackerCountry) {
                        it.copy(troopCount = action.remainingTroops)
                    },
                    countryId = action.defenderCountry,
                ) {
                    it.copy(troopCount = action.movedTroops)
                },
            )

            is GameAction.TargetFortifyCountry -> gameState

            is GameAction.CancelFortify -> gameState

            is GameAction.FortifyCountry -> gameState.copy(
                map = updateStateCountry(
                    countries = updateStateCountry(gameState.map, action.sourceCountry) {
                        it.copy(troopCount = it.troopCount - action.numberTroops)
                    },
                    countryId = action.targetCountry,
                ) {
                    it.copy(troopCount = it.troopCount + action.numberTroops)
                },
                playerFortified = true,
            )

            is GameAction.TradeCards -> applyTradeToCardState(
                gameState = applyTradedCountryTroopBonus(gameState, action)
                    .copy(playerResources = gameState.playerResources + action.troopBonus),
                playerId = gameState.currentPlayerId,
                action = action,
            )

            is GameAction.EndDraft -> gameState.copy(
                phase = TurnPhase.Attack,
                map = clearStateDraftedTroops(gameState.map),
            )

            is GameAction.EndAttack -> gameState.copy(
                phase = TurnPhase.Fortify,
            )

            is GameAction.EndTurn -> {
                val completedMap = clearStateDraftedTroops(gameState.map)
                val (_, startsNextRound) = nextPlayerTurn(
                    playerIds = gameState.players.map(PlayerState::id),
                    currentPlayerId = gameState.currentPlayerId,
                    countryOwnerIds = completedMap.values.map(CountryState::ownerId),
                )
                val nextRoundNumber = if (startsNextRound) {
                    gameState.roundNumber + 1
                } else {
                    gameState.roundNumber
                }
                val resourceGain = GameLogic.calculateResourceGain(mapConfig, completedMap, action.nextPlayerId)
                applyAwardCard(gameState, action).copy(
                    map = completedMap,
                    turnIndex = gameState.turnIndex + 1,
                    roundNumber = nextRoundNumber,
                    currentPlayerId = action.nextPlayerId,
                    phase = TurnPhase.Draft,
                    playerResources = resourceGain,
                    playerResourceGain = resourceGain,
                    playerFortified = false,
                    playerConquered = false,
                )
            }
        }
        return appliedState.copy(nextActionIndex = gameState.nextActionIndex + 1)
    }

    fun applyAction(
        gameView: GameView,
        mapConfig: MapConfig,
        action: GameAction,
    ): GameView {
        val appliedView = when (action) {
            is GameAction.StartGame -> gameView

            is GameAction.AdjustDraftTroops -> gameView.copy(
                map = updateViewCountry(gameView.map, action.country) {
                    it.copy(
                        troopCount = it.troopCount + action.numberTroops,
                        draftedTroops = it.draftedTroops + action.numberTroops,
                    )
                },
                resources = gameView.resources - action.numberTroops,
            )

            is GameAction.TargetCountry -> gameView

            is GameAction.AttackCountry -> applyConquestCardTransfer(
                gameView = applyAttackCountryResult(gameView, action),
                action = action,
            )

            is GameAction.AdjustAttackMove -> gameView.copy(
                map = updateViewCountry(
                    countries = updateViewCountry(gameView.map, action.attackerCountry) {
                        it.copy(troopCount = action.remainingTroops)
                    },
                    countryId = action.defenderCountry,
                ) {
                    it.copy(troopCount = action.movedTroops)
                },
            )

            is GameAction.TargetFortifyCountry -> gameView

            is GameAction.CancelFortify -> gameView

            is GameAction.FortifyCountry -> gameView.copy(
                map = updateViewCountry(
                    countries = updateViewCountry(gameView.map, action.sourceCountry) {
                        it.copy(troopCount = it.troopCount - action.numberTroops)
                    },
                    countryId = action.targetCountry,
                ) {
                    it.copy(troopCount = it.troopCount + action.numberTroops)
                },
                hasFortifiedThisTurn = true,
            )

            is GameAction.TradeCards -> applyTradeToCardView(
                gameView = applyTradedCountryTroopBonus(gameView, action)
                    .copy(resources = gameView.resources + action.troopBonus),
                playerId = gameView.currentPlayerId,
                action = action,
            )

            is GameAction.EndDraft -> gameView.copy(
                phase = TurnPhase.Attack,
                map = clearViewDraftedTroops(gameView.map),
            )

            is GameAction.EndAttack -> gameView.copy(
                phase = TurnPhase.Fortify,
            )

            is GameAction.EndTurn -> {
                val completedMap = clearViewDraftedTroops(gameView.map)
                val (_, startsNextRound) = nextPlayerTurn(
                    playerIds = gameView.players.map(PlayerView::id),
                    currentPlayerId = gameView.currentPlayerId,
                    countryOwnerIds = completedMap.values.map(CountryView::ownerId),
                )
                val nextRoundNumber = if (startsNextRound) {
                    gameView.roundNumber + 1
                } else {
                    gameView.roundNumber
                }
                val resourceGain = GameLogic.calculateResourceGain(
                    mapConfig = mapConfig,
                    countries = completedMap.toCountryStates(),
                    playerId = action.nextPlayerId,
                )
                applyAwardCard(gameView, action).copy(
                    map = completedMap,
                    turnIndex = gameView.turnIndex + 1,
                    roundNumber = nextRoundNumber,
                    currentPlayerId = action.nextPlayerId,
                    phase = TurnPhase.Draft,
                    resources = resourceGain,
                    resourceGain = resourceGain,
                    hasFortifiedThisTurn = false,
                    conqueredCountryThisTurn = false,
                )
            }
        }
        return appliedView.copy(nextActionIndex = gameView.nextActionIndex + 1)
    }

    fun reverseApplyAction(
        gameView: GameView,
        action: GameAction,
        previousAction: GameAction? = null,
    ): GameView? {
        val reversedView = when (action) {
            is GameAction.StartGame -> return null

            is GameAction.AdjustDraftTroops -> gameView.copy(
                map = updateViewCountry(gameView.map, action.country) {
                    it.copy(
                        troopCount = it.troopCount - action.numberTroops,
                        draftedTroops = it.draftedTroops - action.numberTroops,
                    )
                },
                resources = gameView.resources + action.numberTroops,
            )

            is GameAction.TargetCountry -> gameView

            is GameAction.AttackCountry -> reverseAttackCountryResult(gameView, action)
                ?: return null

            is GameAction.AdjustAttackMove -> reverseAdjustAttackMove(gameView, action, previousAction)
                ?: return null

            is GameAction.TargetFortifyCountry -> gameView

            is GameAction.CancelFortify -> gameView

            is GameAction.FortifyCountry -> gameView.copy(
                map = updateViewCountry(
                    countries = updateViewCountry(gameView.map, action.sourceCountry) {
                        it.copy(troopCount = it.troopCount + action.numberTroops)
                    },
                    countryId = action.targetCountry,
                ) {
                    it.copy(troopCount = it.troopCount - action.numberTroops)
                },
                hasFortifiedThisTurn = false,
            )

            is GameAction.TradeCards -> reverseTradeCards(gameView, action)

            is GameAction.EndDraft -> gameView.copy(
                phase = TurnPhase.Draft,
            )

            is GameAction.EndAttack -> gameView.copy(
                phase = TurnPhase.Attack,
            )

            is GameAction.EndTurn -> reverseEndTurn(gameView, action)
        }
        return reversedView.copy(nextActionIndex = action.actionIndex)
    }

    private fun reverseEndTurn(
        gameView: GameView,
        action: GameAction.EndTurn,
    ): GameView {
        val (_, startsNextRound) = nextPlayerTurn(
            playerIds = gameView.players.map(PlayerView::id),
            currentPlayerId = action.playerId,
            countryOwnerIds = gameView.map.values.map(CountryView::ownerId),
        )
        val visibleCards = if (gameView.viewerPlayerId == action.playerId && action.awardedCardId != null) {
            gameView.visibleCards.filterNot { card -> card.id == action.awardedCardId }
        } else {
            gameView.visibleCards
        }
        return gameView.copy(
            players = reverseAwardCard(gameView.players, action),
            turnIndex = (gameView.turnIndex - 1).coerceAtLeast(0),
            roundNumber = if (startsNextRound) (gameView.roundNumber - 1).coerceAtLeast(1) else gameView.roundNumber,
            currentPlayerId = action.playerId,
            phase = TurnPhase.Fortify,
            resources = 0,
            resourceGain = 0,
            visibleCards = visibleCards,
            hasFortifiedThisTurn = false,
            conqueredCountryThisTurn = action.awardedCardId != null,
        )
    }

    private fun reverseAwardCard(
        players: List<PlayerView>,
        action: GameAction.EndTurn,
    ): List<PlayerView> {
        action.awardedCardId ?: return players
        return updateViewPlayer(players, action.playerId) {
            it.copy(cardCount = (it.cardCount - 1).coerceAtLeast(0))
        }
    }

    private fun applyTradeToCardState(
        gameState: GameState,
        playerId: String,
        action: GameAction.TradeCards,
    ): GameState {
        val tradedCardIds = action.cardIds.toSet()
        val hand = gameState.player(playerId).cards
        val tradedCards = hand.filter { it.id in tradedCardIds }
        return gameState.copy(
            players = updateStatePlayer(gameState.players, playerId) {
                it.copy(cards = hand.filterNot { card -> card.id in tradedCardIds })
            },
            cardDiscards = gameState.cardDiscards + tradedCards,
            nextCardTradeBonus = GameLogic.nextTradeBonusAfter(action.troopBonus),
        )
    }

    private fun applyTradeToCardView(
        gameView: GameView,
        playerId: String,
        action: GameAction.TradeCards,
    ): GameView {
        val tradedCardIds = action.cardIds.toSet()
        val visibleCards = if (gameView.viewerPlayerId == playerId) {
            gameView.visibleCards.filterNot { card -> card.id in tradedCardIds }
        } else {
            gameView.visibleCards
        }
        return gameView.copy(
            players = updateViewPlayer(gameView.players, playerId) {
                it.copy(cardCount = (it.cardCount - action.cardIds.size).coerceAtLeast(0))
            },
            visibleCards = visibleCards,
            nextCardTradeBonus = GameLogic.nextTradeBonusAfter(action.troopBonus),
        )
    }

    private fun reverseTradeCards(
        gameView: GameView,
        action: GameAction.TradeCards,
    ): GameView {
        val restoredVisibleCards = if (gameView.viewerPlayerId == action.playerId) {
            action.cardIds.mapNotNull(RiskCardIds::parse)
        } else {
            emptyList()
        }
        return reverseTradedCountryTroopBonus(gameView, action).copy(
            players = updateViewPlayer(gameView.players, action.playerId) {
                it.copy(cardCount = it.cardCount + action.cardIds.size)
            },
            visibleCards = gameView.visibleCards + restoredVisibleCards,
            resources = gameView.resources - action.troopBonus,
            nextCardTradeBonus = action.troopBonus,
        )
    }

    private fun applyTradedCountryTroopBonus(
        gameState: GameState,
        action: GameAction.TradeCards,
    ): GameState {
        val tradedCardIds = action.cardIds.toSet()
        val tradedCountryIds = gameState.player(gameState.currentPlayerId).cards
            .filter { card -> card.id in tradedCardIds }
            .mapNotNull(RiskCard::countryId)

        val updatedMap = tradedCountryIds.fold(gameState.map) { updatedCountries, countryId ->
            val country = updatedCountries[countryId]
            if (country?.ownerId == gameState.currentPlayerId) {
                updateStateCountry(updatedCountries, countryId) {
                    it.copy(troopCount = it.troopCount + TRADED_CARD_COUNTRY_TROOP_BONUS)
                }
            } else {
                updatedCountries
            }
        }
        return gameState.copy(map = updatedMap)
    }

    private fun applyTradedCountryTroopBonus(
        gameView: GameView,
        action: GameAction.TradeCards,
    ): GameView {
        val tradedCountryIds = tradedCountryIds(action)

        val updatedMap = tradedCountryIds.fold(gameView.map) { updatedCountries, countryId ->
            val country = updatedCountries[countryId]
            if (country?.ownerId == action.playerId) {
                updateViewCountry(updatedCountries, countryId) {
                    it.copy(troopCount = it.troopCount + TRADED_CARD_COUNTRY_TROOP_BONUS)
                }
            } else {
                updatedCountries
            }
        }
        return gameView.copy(map = updatedMap)
    }

    private fun reverseTradedCountryTroopBonus(
        gameView: GameView,
        action: GameAction.TradeCards,
    ): GameView {
        val tradedCountryIds = tradedCountryIds(action)

        val updatedMap = tradedCountryIds.fold(gameView.map) { updatedCountries, countryId ->
            val country = updatedCountries[countryId]
            if (country?.ownerId == action.playerId) {
                updateViewCountry(updatedCountries, countryId) {
                    it.copy(troopCount = it.troopCount - TRADED_CARD_COUNTRY_TROOP_BONUS)
                }
            } else {
                updatedCountries
            }
        }
        return gameView.copy(map = updatedMap)
    }

    private fun tradedCountryIds(action: GameAction.TradeCards): List<String> =
        action.cardIds.mapNotNull { cardId -> RiskCardIds.parse(cardId)?.countryId }

    private fun applyAttackCountryResult(
        gameState: GameState,
        action: GameAction.AttackCountry,
    ): GameState {
        val updatedState = gameState.copy(
            map = updateStateCountry(
                countries = updateStateCountry(gameState.map, action.attackerCountry) {
                    it.copy(troopCount = action.attackerTroops - action.attackerLosses - action.movedTroops)
                },
                countryId = action.defenderCountry,
            ) {
                if (action.conquered) {
                    it.copy(
                        ownerId = gameState.map.getValue(action.attackerCountry).ownerId,
                        troopCount = action.movedTroops,
                    )
                } else {
                    it.copy(troopCount = action.defenderTroops - action.defenderLosses)
                }
            },
            phase = if (action.resumedDraft) TurnPhase.Draft else gameState.phase,
            playerConquered = gameState.playerConquered || action.conquered,
        )
        return if (action.resumedDraft) {
            updatedState.copy(map = clearStateDraftedTroops(updatedState.map))
        } else {
            updatedState
        }
    }

    private fun applyAttackCountryResult(
        gameView: GameView,
        action: GameAction.AttackCountry,
    ): GameView {
        val updatedView = gameView.copy(
            map = updateViewCountry(
                countries = updateViewCountry(gameView.map, action.attackerCountry) {
                    it.copy(troopCount = action.attackerTroops - action.attackerLosses - action.movedTroops)
                },
                countryId = action.defenderCountry,
            ) {
                if (action.conquered) {
                    it.copy(
                        ownerId = gameView.map.getValue(action.attackerCountry).ownerId,
                        troopCount = action.movedTroops,
                    )
                } else {
                    it.copy(troopCount = action.defenderTroops - action.defenderLosses)
                }
            },
            phase = if (action.resumedDraft) TurnPhase.Draft else gameView.phase,
            conqueredCountryThisTurn = gameView.conqueredCountryThisTurn || action.conquered,
        )
        return if (action.resumedDraft) {
            updatedView.copy(map = clearViewDraftedTroops(updatedView.map))
        } else {
            updatedView
        }
    }

    private fun reverseAttackCountryResult(
        gameView: GameView,
        action: GameAction.AttackCountry,
    ): GameView? {
        val defenderOwnerId = if (action.conquered) {
            action.defenderOwnerId ?: return null
        } else {
            gameView.map.getValue(action.defenderCountry).ownerId
        }
        val reversedView = gameView.copy(
            map = updateViewCountry(
                countries = updateViewCountry(gameView.map, action.attackerCountry) {
                    it.copy(troopCount = action.attackerTroops)
                },
                countryId = action.defenderCountry,
            ) {
                it.copy(
                    ownerId = defenderOwnerId,
                    troopCount = action.defenderTroops,
                )
            },
            phase = TurnPhase.Attack,
            conqueredCountryThisTurn = if (action.conquered) false else gameView.conqueredCountryThisTurn,
        )
        return reverseConquestCardTransfer(reversedView, action)
    }

    private fun reverseConquestCardTransfer(
        gameView: GameView,
        action: GameAction.AttackCountry,
    ): GameView {
        val defenderPlayerId = action.killedPlayerId ?: return gameView
        val transferredCount = action.conquestCards.size
        if (transferredCount == 0) {
            return gameView
        }

        val visibleCards = when (gameView.viewerPlayerId) {
            action.playerId -> {
                val transferredCardIds = action.conquestCards.toSet()
                gameView.visibleCards.filterNot { card -> card.id in transferredCardIds }
            }

            defenderPlayerId -> gameView.visibleCards + action.conquestCards.mapNotNull(RiskCardIds::parse)

            else -> gameView.visibleCards
        }

        return gameView.copy(
            players = updateViewPlayer(
                players = updateViewPlayer(gameView.players, action.playerId) {
                    it.copy(cardCount = (it.cardCount - transferredCount).coerceAtLeast(0))
                },
                playerId = defenderPlayerId,
            ) {
                it.copy(cardCount = it.cardCount + transferredCount)
            },
            visibleCards = visibleCards,
        )
    }

    private fun reverseAdjustAttackMove(
        gameView: GameView,
        action: GameAction.AdjustAttackMove,
        previousAction: GameAction?,
    ): GameView? {
        val previousMove = when (previousAction) {
            is GameAction.AttackCountry -> if (
                previousAction.conquered &&
                previousAction.attackerCountry == action.attackerCountry &&
                previousAction.defenderCountry == action.defenderCountry
            ) {
                AttackMove(
                    remainingTroops = previousAction.attackerTroops -
                        previousAction.attackerLosses -
                        previousAction.movedTroops,
                    movedTroops = previousAction.movedTroops,
                )
            } else {
                null
            }

            is GameAction.AdjustAttackMove -> if (
                previousAction.attackerCountry == action.attackerCountry &&
                previousAction.defenderCountry == action.defenderCountry
            ) {
                AttackMove(
                    remainingTroops = previousAction.remainingTroops,
                    movedTroops = previousAction.movedTroops,
                )
            } else {
                null
            }

            else -> null
        } ?: return null

        return gameView.copy(
            map = updateViewCountry(
                countries = updateViewCountry(gameView.map, action.attackerCountry) {
                    it.copy(troopCount = previousMove.remainingTroops)
                },
                countryId = action.defenderCountry,
            ) {
                it.copy(troopCount = previousMove.movedTroops)
            },
        )
    }

    private fun applyConquestCardTransfer(
        gameState: GameState,
        action: GameAction.AttackCountry,
    ): GameState {
        val defenderPlayerId = action.killedPlayerId ?: return gameState
        if (action.conquestCards.isEmpty()) {
            return gameState
        }

        val attackerPlayerId = gameState.map.getValue(action.defenderCountry).ownerId
        val transferredCardIds = action.conquestCards.toSet()
        val attackerCards = gameState.player(attackerPlayerId).cards
        val defenderCards = gameState.player(defenderPlayerId).cards
        val transferredCards = defenderCards.filter { it.id in transferredCardIds }
        return gameState.copy(
            players = updateStatePlayer(
                players = updateStatePlayer(gameState.players, attackerPlayerId) {
                    it.copy(cards = attackerCards + transferredCards)
                },
                playerId = defenderPlayerId,
            ) {
                it.copy(cards = defenderCards.filterNot { card -> card.id in transferredCardIds })
            },
        )
    }

    private fun applyConquestCardTransfer(
        gameView: GameView,
        action: GameAction.AttackCountry,
    ): GameView {
        val defenderPlayerId = action.killedPlayerId ?: return gameView
        if (action.conquestCards.isEmpty()) {
            return gameView
        }

        val attackerPlayerId = gameView.map.getValue(action.defenderCountry).ownerId
        val transferredCount = action.conquestCards.size
        return gameView.copy(
            players = updateViewPlayer(
                players = updateViewPlayer(gameView.players, attackerPlayerId) {
                    it.copy(cardCount = it.cardCount + transferredCount)
                },
                playerId = defenderPlayerId,
            ) {
                it.copy(cardCount = (it.cardCount - transferredCount).coerceAtLeast(0))
            },
        )
    }

    private fun applyAwardCard(
        gameState: GameState,
        action: GameAction.EndTurn,
    ): GameState {
        val cardId = action.awardedCardId ?: return gameState
        val card = gameState.cardDeck.firstOrNull { it.id == cardId }
            ?: gameState.cardDiscards.firstOrNull { it.id == cardId }
            ?: return gameState
        val awardedHand = gameState.player(action.playerId).cards + card
        return gameState.copy(
            cardDeck = gameState.cardDeck.filterNot { it.id == cardId },
            cardDiscards = gameState.cardDiscards.filterNot { it.id == cardId },
            players = updateStatePlayer(gameState.players, action.playerId) {
                it.copy(cards = awardedHand)
            },
        )
    }

    private fun applyAwardCard(
        gameView: GameView,
        action: GameAction.EndTurn,
    ): GameView {
        action.awardedCardId ?: return gameView
        return gameView.copy(
            players = updateViewPlayer(gameView.players, action.playerId) {
                it.copy(cardCount = it.cardCount + 1)
            },
        )
    }

    private fun nextPlayerTurn(
        playerIds: List<String>,
        currentPlayerId: String,
        countryOwnerIds: Iterable<String>,
    ): Pair<String, Boolean> {
        val activePlayerIds = playerIds.filter { playerId ->
            countryOwnerIds.any { ownerId -> ownerId == playerId }
        }
        if (activePlayerIds.isEmpty()) {
            ErrorCode.GAME_NO_ACTIVE_PLAYERS.raise()
        }
        val currentPlayerIndex = playerIds.indexOf(currentPlayerId)
        if (currentPlayerIndex < 0) {
            ErrorCode.GAME_CURRENT_PLAYER_NOT_FOUND.raise("playerId" to currentPlayerId)
        }

        for (offset in 1..playerIds.size) {
            val nextPlayerIndex = (currentPlayerIndex + offset) % playerIds.size
            val nextPlayerId = playerIds[nextPlayerIndex]
            if (nextPlayerId in activePlayerIds) {
                return nextPlayerId to (nextPlayerIndex <= currentPlayerIndex)
            }
        }

        ErrorCode.GAME_NO_ACTIVE_PLAYERS.raise()
    }

    private fun updateStatePlayer(
        players: List<PlayerState>,
        playerId: String,
        update: (PlayerState) -> PlayerState,
    ): List<PlayerState> =
        players.map { player ->
            if (player.id == playerId) update(player) else player
        }

    private fun updateViewPlayer(
        players: List<PlayerView>,
        playerId: String,
        update: (PlayerView) -> PlayerView,
    ): List<PlayerView> =
        players.map { player ->
            if (player.id == playerId) update(player) else player
        }

    private fun updateStateCountry(
        countries: Map<String, CountryState>,
        countryId: String,
        update: (CountryState) -> CountryState,
    ): Map<String, CountryState> = countries.toMutableMap().also {
        it[countryId] = update(countries.getValue(countryId))
    }

    private fun updateViewCountry(
        countries: Map<String, CountryView>,
        countryId: String,
        update: (CountryView) -> CountryView,
    ): Map<String, CountryView> = countries.toMutableMap().also {
        it[countryId] = update(countries.getValue(countryId))
    }

    private fun clearStateDraftedTroops(countries: Map<String, CountryState>): Map<String, CountryState> =
        countries.mapValues { (_, country) ->
            if (country.draftedTroops == 0) country else country.copy(draftedTroops = 0)
        }

    private fun clearViewDraftedTroops(countries: Map<String, CountryView>): Map<String, CountryView> =
        countries.mapValues { (_, country) ->
            if (country.draftedTroops == 0) country else country.copy(draftedTroops = 0)
        }

    private fun Map<String, CountryView>.toCountryStates(): Map<String, CountryState> =
        mapValues { (_, country) ->
            CountryState(
                ownerId = country.ownerId,
                troopCount = country.troopCount,
                draftedTroops = country.draftedTroops,
            )
        }
}
