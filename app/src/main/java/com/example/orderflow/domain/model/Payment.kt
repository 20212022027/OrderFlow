package com.example.orderflow.domain.model

data class Payment(
    val id: String,
    val orderId: String,
    val amount: Long,
    val method: PaymentMethod,
    val receivedByUserId: String,
    val createdAt: Long
)
