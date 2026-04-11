package com.lithylabs.allies

import kotlin.random.*

object GameLogic {
    val DEFAULT_PLAYER_IDS: List<Int> = (0..6).toList()
    const val DEFAULT_INITIAL_TROOPS_PER_PLAYER = 16
    private val playerColorPalette = listOf(
        0xFFE53935.toInt(),
        0xFF1E88E5.toInt(),
        0xFF43A047.toInt(),
        0xFFFDD835.toInt(),
        0xFF8E24AA.toInt(),
        0xFFFB8C00.toInt(),
        0xFF00897B.toInt(),
        0xFF6D4C41.toInt(),
    )

    fun initializeBoard(
        mapConfig: MapConfig,
        playerIds: List<Int> = DEFAULT_PLAYER_IDS,
        initialTroopsPerPlayer: Int = DEFAULT_INITIAL_TROOPS_PER_PLAYER,
        random: Random = Random.Default,
    ): GameState {
        require(playerIds.isNotEmpty()) { "At least one player is required." }
        require(playerIds.size <= playerColorPalette.size) {
            "Only ${playerColorPalette.size} unique player colors are available, but received ${playerIds.size} players."
        }

        val countryIds = mapConfig.countries.map { it.id }
        val shuffledCountryIds = countryIds.shuffled(random)
        val countries = linkedMapOf<String, CountryState>()
        val ownedCountryIdsByPlayer = playerIds.associateWith { mutableListOf<String>() }
        val players = playerIds
            .zip(playerColorPalette.shuffled(random))
            .associate { (playerId, colorArgb) ->
                playerId to PlayerState(
                    id = playerId,
                    colorArgb = colorArgb,
                )
            }

        shuffledCountryIds.forEachIndexed { index, countryId ->
            val ownerId = playerIds[index % playerIds.size]
            countries[countryId] = CountryState(
                ownerId = ownerId,
                troopCount = 1,
            )
            ownedCountryIdsByPlayer.getValue(ownerId) += countryId
        }

        playerIds.forEach { playerId ->
            val ownedCountryIds = ownedCountryIdsByPlayer.getValue(playerId)
            require(ownedCountryIds.size <= initialTroopsPerPlayer) {
                "Player $playerId owns ${ownedCountryIds.size} countries, which exceeds the initial troop target of $initialTroopsPerPlayer."
            }

            repeat(initialTroopsPerPlayer - ownedCountryIds.size) {
                val countryId = ownedCountryIds.random(random)
                val currentCountryState = countries.getValue(countryId)
                countries[countryId] = currentCountryState.copy(
                    troopCount = currentCountryState.troopCount + 1,
                )
            }
        }

        return GameState(
            players = players,
            countries = countries,
        )
    }
}
