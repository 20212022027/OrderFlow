
package com.example.orderflow.domain.model

data class RegisteredPayment(
    val payment: Payment,
    val summary: PaymentSummary
)
