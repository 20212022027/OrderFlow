
package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.LoginRequestDto
import com.example.orderflow.data.remote.dto.LoginResponseDto
import com.example.orderflow.data.remote.dto.CurrentUserResponseDto
import com.example.orderflow.data.remote.dto.ChangePasswordRequestDto
import com.example.orderflow.data.remote.dto.ChangePasswordResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

interface AuthApi {
    @POST("auth/session/renew")
    suspend fun renew(@Header("Authorization") authorization:String):Response<LoginResponseDto>


    @POST("auth/login")
    suspend fun login(
        @Body request: LoginRequestDto
    ): Response<LoginResponseDto>

    @GET("auth/me")
    suspend fun getCurrentUser(
        @Header("Authorization")
        authorization: String
    ): Response<CurrentUserResponseDto>

    @POST("auth/change-password")
    suspend fun changePassword(
        @Header("Authorization")
        authorization: String,

        @Body request: ChangePasswordRequestDto
    ): Response<ChangePasswordResponseDto>
}
