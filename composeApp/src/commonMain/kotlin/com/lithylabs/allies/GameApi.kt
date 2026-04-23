package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*

interface GameApi {
    suspend fun login(request: GameServiceRequest.Login): GameServiceResponse.Login
    fun createGame(request: GameServiceRequest.CreateGame): GameServiceResponse.CreateGame
    fun joinGame(request: GameServiceRequest.JoinGame): GameServiceResponse.JoinGame
    fun leaveGame(request: GameServiceRequest.LeaveGame): GameServiceResponse.LeaveGame
    fun submitAction(request: GameServiceRequest.SubmitAction): GameServiceResponse.SubmitAction
}
