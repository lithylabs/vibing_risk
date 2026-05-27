package com.lithylabs.allies.shared.service

class InMemoryGameSetupStore : GameSetupStore {
    private val setups = mutableMapOf<String, GameSetup>()

    override fun getSetup(setupId: String): GameSetup =
        setups[setupId] ?: ErrorCode.GAME_SETUP_NOT_FOUND.raise("setupId" to setupId)

    override fun storeSetup(setup: GameSetup) {
        setups[setup.id] = setup
    }

    override fun deleteSetup(setupId: String) {
        setups.remove(setupId)
    }

    override fun listSetups(): List<GameSetup> = setups.values.toList()
}
