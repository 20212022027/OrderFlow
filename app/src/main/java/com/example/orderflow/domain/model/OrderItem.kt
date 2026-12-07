package com.example.orderflow.domain.model

data class OrderItem(
    val id: String,
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unitPrice: Long
) {
    val totalPrice: Long
        get() = quantity * unitPrice
}
