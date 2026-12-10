
package com.example.orderflow.domain.model

enum class OrderPaymentStatus {
    UNPAID,
    PARTIALLY_PAID,
    PAID
}

data class PaymentSummary(
    val totalAmount: Long,
    val paidAmount: Long,
    val remainingAmount: Long,
    val cashPaid: Long,
    val cardPaid: Long,
    val paymentStatus: OrderPaymentStatus
)
