package com.example.orderflow.data.remote.api

import androidx.annotation.Keep
import com.example.orderflow.data.remote.dto.ChangePasswordRequestDto
import com.example.orderflow.data.remote.dto.ChangePasswordResponseDto
import com.google.gson.annotations.SerializedName
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

@Keep data class ProfileDto(
    @SerializedName("userId") val userId: String?, @SerializedName("role") val role: String?,
    @SerializedName("firstName") val firstName: String?, @SerializedName("lastName") val lastName: String?,
    @SerializedName("phoneNumber") val phoneNumber: String?, @SerializedName("accessCode") val accessCode: String?,
    @SerializedName("createdAt") val createdAt: String?, @SerializedName("lastLoginAt") val lastLoginAt: String?,
    @SerializedName("hasPhoto") val hasPhoto: Boolean?
)
interface ProfileApi {
    @GET("auth/profile") suspend fun profile(@Header("Authorization") auth: String): Response<ProfileDto>
    @Streaming @GET("auth/profile/photo") suspend fun photo(@Header("Authorization") auth: String): Response<ResponseBody>
    @PUT("auth/profile/photo") suspend fun upload(@Header("Authorization") auth: String, @Body photo: RequestBody): Response<ChangePasswordResponseDto>
    @DELETE("auth/profile/photo") suspend fun remove(@Header("Authorization") auth: String): Response<ChangePasswordResponseDto>
    @POST("auth/profile/change-password") suspend fun changePassword(@Header("Authorization") auth: String, @Body request: ChangePasswordRequestDto): Response<ChangePasswordResponseDto>
}
