package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*

interface GameApi {
    suspend fun login(request: GameServiceRequest.Login): GameServiceResponse.Login
    suspend fun createGame(request: GameServiceRequest.CreateGame): GameServiceResponse.CreateGame
    suspend fun joinGame(request: GameServiceRequest.JoinGame): GameServiceResponse.JoinGame
    suspend fun leaveGame(request: GameServiceRequest.LeaveGame): GameServiceResponse.LeaveGame
    suspend fun submitAction(request: GameServiceRequest.SubmitAction): GameServiceResponse.SubmitAction
}
