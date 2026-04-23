package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.service.*

class SimulatedGameApi(
    private val lambda: SimulatedGameServiceLambda,
) : GameApi {
    override suspend fun login(request: GameServiceRequest.Login): GameServiceResponse.Login =
        lambda.handleRequest(request) as? GameServiceResponse.Login
            ?: error("Missing Login response.")

    override fun createGame(request: GameServiceRequest.CreateGame): GameServiceResponse.CreateGame =
        lambda.handleRequest(request) as? GameServiceResponse.CreateGame
            ?: error("Missing CreateGame response.")

    override fun joinGame(request: GameServiceRequest.JoinGame): GameServiceResponse.JoinGame =
        lambda.handleRequest(request) as? GameServiceResponse.JoinGame
            ?: error("Missing JoinGame response.")

    override fun leaveGame(request: GameServiceRequest.LeaveGame): GameServiceResponse.LeaveGame =
        lambda.handleRequest(request) as? GameServiceResponse.LeaveGame
            ?: error("Missing LeaveGame response.")

    override fun submitAction(request: GameServiceRequest.SubmitAction): GameServiceResponse.SubmitAction =
        lambda.handleRequest(request) as? GameServiceResponse.SubmitAction
            ?: error("Missing SubmitAction response.")
}
