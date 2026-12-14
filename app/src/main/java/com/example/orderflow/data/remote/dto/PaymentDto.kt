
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
    val method: String,

    @SerializedName("allowOverpayment")
    val allowOverpayment: Boolean = false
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
    val paymentStatus: String?,
    @SerializedName("overpaidAmount") val overpaidAmount: Long? = null,
    @SerializedName("approvedShortfall") val approvedShortfall: Long? = null,
    @SerializedName("paymentIssueStatus") val paymentIssueStatus: String? = null,
    @SerializedName("paymentIssueReason") val paymentIssueReason: String? = null,
    @SerializedName("paymentDecisionReason") val paymentDecisionReason: String? = null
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
    val excess = overpaidAmount ?: 0L
    val shortfall = approvedShortfall ?: 0L
    require(paid >= 0 && excess == (paid - total).coerceAtLeast(0))
    require(shortfall in 0..(total - paid).coerceAtLeast(0))
    require(shortfall == 0L || (paymentIssueStatus == "ACCEPTED" && shortfall == total - paid))
    require(remaining == (total - paid - shortfall).coerceAtLeast(0))
    require(paymentIssueStatus == null || paymentIssueStatus in setOf("OPEN","ACCEPTED","REQUIRE_FULL","REJECTED","RESOLVED"))
    require(cash >= 0 && card >= 0)
    require(Math.addExact(cash, card) == paid)

    val status = OrderPaymentStatus.valueOf(
        requireNotNull(paymentStatus)
    )

    val expectedStatus = when {
        excess > 0 -> OrderPaymentStatus.OVERPAID
        shortfall > 0 -> OrderPaymentStatus.SHORT_PAYMENT_ACCEPTED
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
        paymentStatus = status,
        overpaidAmount = excess, approvedShortfall = shortfall,
        paymentIssueStatus = paymentIssueStatus, paymentIssueReason = paymentIssueReason, paymentDecisionReason = paymentDecisionReason
    )
}

fun CreatePaymentResponseDto.toDomain(): RegisteredPayment {

    return RegisteredPayment(
        payment = requireNotNull(payment).toDomain(),
        summary = requireNotNull(summary).toDomain()
    )
}

@Keep
data class PaymentIssueRequestDto(@SerializedName("action") val action: String, @SerializedName("reason") val reason: String)
@Keep
data class PaymentIssueResponseDto(@SerializedName("message") val message: String?)
