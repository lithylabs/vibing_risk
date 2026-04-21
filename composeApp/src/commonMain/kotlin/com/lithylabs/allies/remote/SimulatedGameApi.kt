package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.service.*

class SimulatedGameApi(
    private val lambda: SimulatedGameServiceLambda,
) : GameApi {
    override fun createAiGame(request: GameServiceRequest.CreateAiGame): GameServiceResponse.CreateAiGame =
        lambda.handleRequest(request) as? GameServiceResponse.CreateAiGame
            ?: error("Missing CreateAiGame response.")

    override fun submitAction(request: GameServiceRequest.SubmitAction): GameServiceResponse.SubmitAction =
        lambda.handleRequest(request) as? GameServiceResponse.SubmitAction
            ?: error("Missing SubmitAction response.")
}
