
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
data class HealthResponseDto(
    @SerializedName("status")
    val status: String?
)
