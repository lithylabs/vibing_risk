package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*

interface GameApi {
    fun createAiGame(request: GameServiceRequest.CreateAiGame): GameServiceResponse.CreateAiGame
    fun submitAction(request: GameServiceRequest.SubmitAction): GameServiceResponse.SubmitAction
}
