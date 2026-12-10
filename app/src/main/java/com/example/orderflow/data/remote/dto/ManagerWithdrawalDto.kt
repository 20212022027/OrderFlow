
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.ManagerWithdrawal
import com.example.orderflow.domain.model.WithdrawalRequest
import com.example.orderflow.domain.model.WithdrawalMethod
import com.example.orderflow.domain.model.WithdrawalStatus
import java.time.OffsetDateTime

@Keep
class WithdrawalDetailsDto(

    @SerializedName("id")
    val id: String?,

    @SerializedName("courierId")
    val courierId: String?,

    @SerializedName("walletId")
    val walletId: String?,

    @SerializedName("amount")
    val amount: Long?,

    @SerializedName("method")
    val method: String?,

    @SerializedName("status")
    val status: String?,

    @SerializedName("transferDetails")
    val transferDetails: String?,

    @SerializedName("scheduledAt")
    val scheduledAt: String?,

    @SerializedName("meetingLocation")
    val meetingLocation: String?,

    @SerializedName("managerId")
    val managerId: String?,

    @SerializedName("managerNote")
    val managerNote: String?,

    @SerializedName("rescheduleReason")
    val rescheduleReason: String?,

    @SerializedName("rejectionReason")
    val rejectionReason: String?,

    @SerializedName("managerConfirmedAt")
    val managerConfirmedAt: String?,

    @SerializedName("courierConfirmedAt")
    val courierConfirmedAt: String?,

    @SerializedName("completedAt")
    val completedAt: String?,

    @SerializedName("createdAt")
    val createdAt: String?,

    @SerializedName("updatedAt")
    val updatedAt: String?,

    @SerializedName("currency")
    val currency: String?
)

@Keep
class ManagerWithdrawalDto(

    @SerializedName("courierName")
    val courierName: String?,

    @SerializedName("withdrawal")
    val withdrawal: WithdrawalDetailsDto?
)

private fun String.toEpochMillis(): Long {

    return OffsetDateTime
        .parse(this)
        .toInstant()
        .toEpochMilli()
}

fun WithdrawalDetailsDto.toDomain(): WithdrawalRequest {

    val withdrawalAmount = requireNotNull(amount)

    require(withdrawalAmount > 0)
    require(currency == "USD")

    return WithdrawalRequest(

        id = requireNotNull(id),
        courierId = requireNotNull(courierId),
        walletId = requireNotNull(walletId),

        amount = withdrawalAmount,

        method = WithdrawalMethod.valueOf(
            requireNotNull(method)
        ),

        status = WithdrawalStatus.valueOf(
            requireNotNull(status)
        ),

        transferDetails = transferDetails,
        scheduledAt = scheduledAt?.toEpochMillis(),
        meetingLocation = meetingLocation,
        managerId = managerId,
        managerNote = managerNote.orEmpty(),
        rescheduleReason = rescheduleReason,
        rejectionReason = rejectionReason,

        createdAt = requireNotNull(createdAt)
            .toEpochMillis(),

        updatedAt = updatedAt?.toEpochMillis(),

        managerConfirmedAt =
            managerConfirmedAt?.toEpochMillis(),

        courierConfirmedAt =
            courierConfirmedAt?.toEpochMillis(),

        completedAt = completedAt?.toEpochMillis()
    )
}

fun ManagerWithdrawalDto.toDomain(): ManagerWithdrawal {

    val details = requireNotNull(withdrawal)

    return ManagerWithdrawal(
        courierName = requireNotNull(courierName),
        withdrawal = details.toDomain(),
        currency = requireNotNull(details.currency)
    )
}
