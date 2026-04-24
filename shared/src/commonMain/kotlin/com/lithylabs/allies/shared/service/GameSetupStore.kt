package com.lithylabs.allies.shared.service

interface GameSetupStore {
    fun getSetup(setupId: String): GameSetup

    fun storeSetup(setup: GameSetup)

    fun deleteSetup(setupId: String)

    fun listSetups(): List<GameSetup>
}
