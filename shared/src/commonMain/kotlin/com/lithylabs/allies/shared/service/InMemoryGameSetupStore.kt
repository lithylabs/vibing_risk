package com.lithylabs.allies.shared.service

class InMemoryGameSetupStore : GameSetupStore {
    private val setups = mutableMapOf<String, GameSetup>()

    override fun getSetup(setupId: String): GameSetup =
        setups[setupId] ?: error("Game setup $setupId was not found.")

    override fun storeSetup(setup: GameSetup) {
        setups[setup.id] = setup
    }

    override fun deleteSetup(setupId: String) {
        setups.remove(setupId)
    }

    override fun listSetups(): List<GameSetup> = setups.values.toList()
}
