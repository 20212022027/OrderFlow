
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.*
import java.time.OffsetDateTime

@Keep
data class CreatePaymentRequestDto(
    @SerializedName("amount")
    val amount: Long,

    @SerializedName("method")
    val method: String
)

@Keep
data class PaymentDto(
    @SerializedName("id")
    val id: String?,

    @SerializedName("orderId")
    val orderId: String?,

    @SerializedName("amount")
    val amount: Long?,

    @SerializedName("method")
    val method: String?,

    @SerializedName("receivedByUserId")
    val receivedByUserId: String?,

    @SerializedName("createdAt")
    val createdAt: String?
)

@Keep
data class PaymentSummaryDto(
    @SerializedName("totalAmount")
    val totalAmount: Long?,

    @SerializedName("paidAmount")
    val paidAmount: Long?,

    @SerializedName("remainingAmount")
    val remainingAmount: Long?,

    @SerializedName("cashPaid")
    val cashPaid: Long?,

    @SerializedName("cardPaid")
    val cardPaid: Long?,

    @SerializedName("paymentStatus")
    val paymentStatus: String?
)

@Keep
data class CreatePaymentResponseDto(
    @SerializedName("payment")
    val payment: PaymentDto?,

    @SerializedName("summary")
    val summary: PaymentSummaryDto?
)

fun PaymentDto.toDomain(): Payment {

    val paymentAmount = requireNotNull(amount)

    require(paymentAmount > 0)

    return Payment(
        id = requireNotNull(id),
        orderId = requireNotNull(orderId),
        amount = paymentAmount,
        method = PaymentMethod.valueOf(
            requireNotNull(method)
        ),
        receivedByUserId = requireNotNull(receivedByUserId),
        createdAt = OffsetDateTime
            .parse(requireNotNull(createdAt))
            .toInstant()
            .toEpochMilli()
    )
}

fun PaymentSummaryDto.toDomain(): PaymentSummary {

    val total = requireNotNull(totalAmount)
    val paid = requireNotNull(paidAmount)
    val remaining = requireNotNull(remainingAmount)
    val cash = requireNotNull(cashPaid)
    val card = requireNotNull(cardPaid)

    require(total >= 0)
    require(paid in 0..total)
    require(remaining == total - paid)
    require(cash >= 0 && card >= 0)
    require(Math.addExact(cash, card) == paid)

    val status = OrderPaymentStatus.valueOf(
        requireNotNull(paymentStatus)
    )

    val expectedStatus = when {
        remaining == 0L -> OrderPaymentStatus.PAID
        paid == 0L -> OrderPaymentStatus.UNPAID
        else -> OrderPaymentStatus.PARTIALLY_PAID
    }

    require(status == expectedStatus)

    return PaymentSummary(
        totalAmount = total,
        paidAmount = paid,
        remainingAmount = remaining,
        cashPaid = cash,
        cardPaid = card,
        paymentStatus = status
    )
}

fun CreatePaymentResponseDto.toDomain(): RegisteredPayment {

    return RegisteredPayment(
        payment = requireNotNull(payment).toDomain(),
        summary = requireNotNull(summary).toDomain()
    )
}
