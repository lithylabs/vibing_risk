package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

object GamePlayerFactory {
    private val playerColorPaletteIndexes = (0 until GameLogic.MAX_PLAYERS).toList()

    fun createPlayers(
        humanIds: List<Int> = GameLogic.DEFAULT_PLAYER_IDS,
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
                )
            }
    }

    private fun generateAiPlayerIds(
        occupiedPlayerIds: Set<Int>,
        aiCount: Int,
    ): List<Int> {
        require(aiCount >= 0) { "AI count must be non-negative." }
        return GameLogic.DEFAULT_PLAYER_IDS
            .filterNot { it in occupiedPlayerIds }
            .take(aiCount)
    }

    private fun createPlayer(
        playerId: Int,
        colorPaletteIndex: Int,
        controller: PlayerController,
    ): PlayerState =
        PlayerState(
            id = playerId,
            colorPaletteIndex = colorPaletteIndex,
            controller = controller,
            name = PlayerNames.nameFor(
                playerId = playerId,
                colorPaletteIndex = colorPaletteIndex,
                controller = controller,
            ),
        )
}
