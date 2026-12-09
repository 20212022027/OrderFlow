
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
class LoginRequestDto(
    @SerializedName("accessCode")
    val accessCode: String,

    @SerializedName("password")
    val password: String
)

@Keep
class LoginResponseDto(
    @SerializedName("userId")
    val userId: String?,

    @SerializedName("role")
    val role: String?,

    @SerializedName("mustChangePassword")
    val mustChangePassword: Boolean?,

    @SerializedName("accessToken")
    val accessToken: String?,

    @SerializedName("expiresIn")
    val expiresIn: Long?
)

@Keep
data class CurrentUserResponseDto(
    @SerializedName("userId")
    val userId: String?,

    @SerializedName("role")
    val role: String?,

    @SerializedName("mustChangePassword")
    val mustChangePassword: Boolean?
)

@Keep
class ChangePasswordRequestDto(
    @SerializedName("currentPassword")
    val currentPassword: String,

    @SerializedName("newPassword")
    val newPassword: String
)

@Keep
data class ChangePasswordResponseDto(
    @SerializedName("message")
    val message: String?
)

@Keep
data class ErrorResponseDto(
    @SerializedName("message")
    val message: String?
)
