
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
data class ScheduleWithdrawalRequestDto(

    @SerializedName("scheduledAt")
    val scheduledAt: String,

    @SerializedName("meetingLocation")
    val meetingLocation: String?,

    @SerializedName("managerNote")
    val managerNote: String
)

@Keep
data class RescheduleWithdrawalRequestDto(

    @SerializedName("scheduledAt")
    val scheduledAt: String,

    @SerializedName("meetingLocation")
    val meetingLocation: String?,

    @SerializedName("managerNote")
    val managerNote: String?,

    @SerializedName("reason")
    val reason: String
)

@Keep
data class WithdrawalReasonRequestDto(

    @SerializedName("reason")
    val reason: String
)

@Keep
data class WithdrawalActionResponseDto(

    @SerializedName("withdrawalId")
    val withdrawalId: String?,

    @SerializedName("status")
    val status: String?,

    @SerializedName("message")
    val message: String?
)
