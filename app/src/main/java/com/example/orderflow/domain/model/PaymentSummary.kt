
package com.example.orderflow.domain.model

enum class OrderPaymentStatus {
    UNPAID,
    PARTIALLY_PAID,
    PAID,
    OVERPAID,
    SHORT_PAYMENT_ACCEPTED
}

data class PaymentSummary(
    val totalAmount: Long,
    val paidAmount: Long,
    val remainingAmount: Long,
    val cashPaid: Long,
    val cardPaid: Long,
    val paymentStatus: OrderPaymentStatus,
    val overpaidAmount: Long = 0,
    val approvedShortfall: Long = 0,
    val paymentIssueStatus: String? = null,
    val paymentIssueReason: String? = null,
    val paymentDecisionReason: String? = null
)
