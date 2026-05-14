package com.lithylabs.allies.shared.feature.game.domain.state

object PlayerNames {
    private val generalNames = listOf(
        "Ashford",
        "Blackwell",
        "Caldwell",
        "Davenport",
        "Ellis",
        "Fairfax",
        "Grayson",
        "Hawthorne",
        "Irons",
        "Kensington",
        "Locke",
        "Mercer",
        "North",
        "Pierce",
        "Quinn",
        "Rourke",
        "Sterling",
        "Thorne",
        "Voss",
        "West",
    )

    fun nameFor(
        playerId: String,
        colorPaletteIndex: Int,
        controller: PlayerController,
    ): String = when (controller) {
        PlayerController.Human -> "Player $playerId"
        PlayerController.RandomAi -> "Captain ${generalNames[colorPaletteIndex % generalNames.size]}"
        PlayerController.JeffreyAi -> "Major ${generalNames[colorPaletteIndex % generalNames.size]}"
    }
}
