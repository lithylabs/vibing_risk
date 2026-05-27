package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

object GamePlayerFactory {
    private val playerColorPaletteIndexes = (0 until GameLogic.MAX_PLAYERS).toList()
    private val randomAiControllerOptions = listOf(
        PlayerController.RandomAi,
        PlayerController.JeffreyAi,
    )

    fun createPlayers(
        humanIds: List<String> = GameLogic.DEFAULT_PLAYER_IDS,
        humanNamesById: Map<String, String> = emptyMap(),
        aiControllers: List<PlayerController> = emptyList(),
        random: Random = Random.Default,
    ): List<PlayerState> {
        require(aiControllers.none { it == PlayerController.Human }) {
            "AI controllers must not include Human."
        }
        require(humanIds.size + aiControllers.size <= GameLogic.MAX_PLAYERS) {
            "No more than ${GameLogic.MAX_PLAYERS} players are supported, but received ${humanIds.size + aiControllers.size} players."
        }
        val aiIds = generateAiPlayerIds(
            occupiedPlayerIds = humanIds.toSet(),
            aiCount = aiControllers.size,
        )
        val playerIds = humanIds + aiIds
        val controllersByPlayerId = humanIds.associateWith { PlayerController.Human } +
            aiIds.zip(aiControllers).toMap()
        return playerIds
            .zip(playerColorPaletteIndexes.shuffled(random))
            .map { (playerId, colorPaletteIndex) ->
                val controller = controllersByPlayerId.getValue(playerId)
                createPlayer(
                    playerId = playerId,
                    colorPaletteIndex = colorPaletteIndex,
                    controller = controller,
                    name = humanNamesById[playerId],
                )
            }
    }

    fun randomAiControllers(
        count: Int,
        random: Random = Random.Default,
    ): List<PlayerController> {
        require(count >= 0) { "AI count must be non-negative." }
        return List(count) { randomAiControllerOptions.random(random) }
    }

    private fun generateAiPlayerIds(
        occupiedPlayerIds: Set<String>,
        aiCount: Int,
    ): List<String> {
        require(aiCount >= 0) { "AI count must be non-negative." }
        return generateSequence(0) { it + 1 }
            .map { index -> "Ai$index" }
            .filterNot { playerId -> playerId in occupiedPlayerIds }
            .take(aiCount)
            .toList()
    }

    private fun createPlayer(
        playerId: String,
        colorPaletteIndex: Int,
        controller: PlayerController,
        name: String?,
    ): PlayerState =
        PlayerState(
            id = playerId,
            colorPaletteIndex = colorPaletteIndex,
            controller = controller,
            name = name ?: PlayerNames.nameFor(
                playerId = playerId,
                colorPaletteIndex = colorPaletteIndex,
                controller = controller,
            ),
        )
}
