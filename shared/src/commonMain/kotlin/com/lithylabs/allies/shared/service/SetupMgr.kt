package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

class SetupMgr(
    private val gameSetupStore: GameSetupStore,
    private val loginMgr: LoginMgr,
    private val gameService: GameService,
    private val defaultMapConfig: MapConfig,
    private val currentTimeMillis: () -> Long,
    private val nextSetupId: () -> String,
    private val nextGameId: () -> String,
) {
    companion object {
        const val REMOTE_PLAYER_TARGET = 6
        const val REMOTE_SETUP_START_DELAY_MS = 6_000L
    }

    fun playRemote(playerId: String): GameSetup {
        val player = loginMgr.player(playerId)
            ?: ErrorCode.PLAYER_LOGIN_REQUIRED.raise("playerId" to playerId)
        val existingSetup = gameSetupStore.listSetups()
            .firstOrNull { setup ->
                setup.status == GameSetupStatus.Waiting &&
                    setup.players.any { it.id == playerId }
            }
            ?: gameSetupStore.listSetups()
                .firstOrNull { setup ->
                    setup.status == GameSetupStatus.Waiting &&
                        setup.players.size < REMOTE_PLAYER_TARGET
                }
        if (existingSetup == null) {
            return GameSetup(
                id = nextSetupId(),
                status = GameSetupStatus.Waiting,
                players = listOf(player),
                createdAtEpochMillis = currentTimeMillis(),
            ).also(gameSetupStore::storeSetup)
        }

        val updatedSetup = if (existingSetup.players.any { it.id == playerId }) {
            existingSetup
        } else {
            existingSetup.copy(players = existingSetup.players + player)
        }
        gameSetupStore.storeSetup(updatedSetup)
        return updatedSetup
    }

    fun checkRemotePlayStatus(
        setupId: String,
        playerId: String,
    ): GameSetup {
        val setup = gameSetupStore.getSetup(setupId)
        if (setup.players.none { it.id == playerId }) {
            ErrorCode.PLAYER_NOT_IN_SETUP.raise(
                "playerId" to playerId,
                "setupId" to setupId,
            )
        }
        if (setup.status == GameSetupStatus.Started) {
            return setup
        }

        val shouldStart = setup.players.size >= REMOTE_PLAYER_TARGET ||
            currentTimeMillis() - setup.createdAtEpochMillis >= REMOTE_SETUP_START_DELAY_MS
        if (!shouldStart) {
            return setup
        }
        return startSetup(setup)
    }

    fun playCancel(
        setupId: String,
        playerId: String,
    ): PlayCancelResult {
        val setup = gameSetupStore.getSetup(setupId)
        if (setup.status == GameSetupStatus.Started) {
            return PlayCancelResult(setupDeleted = false)
        }
        val remainingPlayers = setup.players.filterNot { it.id == playerId }
        return if (remainingPlayers.isEmpty()) {
            gameSetupStore.deleteSetup(setupId)
            PlayCancelResult(setupDeleted = true)
        } else {
            gameSetupStore.storeSetup(setup.copy(players = remainingPlayers))
            PlayCancelResult(setupDeleted = false)
        }
    }

    private fun startSetup(setup: GameSetup): GameSetup {
        val gamePlayerAssignments = setup.players.mapIndexed { index, player ->
            player.id to index
        }.toMap()
        val humanGamePlayerIds = gamePlayerAssignments.values.toList()
        val aiCount = when {
            humanGamePlayerIds.size >= REMOTE_PLAYER_TARGET -> 0
            humanGamePlayerIds.size >= 4 -> 0
            else -> REMOTE_PLAYER_TARGET - humanGamePlayerIds.size
        }
        val aiPlayerIds = generateAiPlayerIds(
            occupiedPlayerIds = humanGamePlayerIds.toSet(),
            aiCount = aiCount,
        )
        val playerIds = humanGamePlayerIds + aiPlayerIds
        val playerControllers = playerIds.associateWith { playerId ->
            if (playerId in humanGamePlayerIds) PlayerController.Human else PlayerController.RandomAi
        }
        val gameId = nextGameId()
        gameService.createGame(
            gameId = gameId,
            playerIds = playerIds,
            playerControllers = playerControllers,
            mapConfig = defaultMapConfig,
        )
        return setup.copy(
            status = GameSetupStatus.Started,
            startedGameId = gameId,
            gamePlayerAssignments = gamePlayerAssignments,
        ).also(gameSetupStore::storeSetup)
    }

    private fun generateAiPlayerIds(
        occupiedPlayerIds: Set<Int>,
        aiCount: Int,
    ): List<Int> = buildList {
        var nextPlayerId = 0
        repeat(aiCount) {
            while (nextPlayerId in occupiedPlayerIds || nextPlayerId in this) {
                nextPlayerId++
            }
            add(nextPlayerId)
            nextPlayerId++
        }
    }
}
