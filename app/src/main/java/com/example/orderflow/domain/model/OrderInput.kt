
package com.example.orderflow.domain.model

data class OrderItemInput(
    val productId: String,
    val quantity: Int
)

data class OrderInput(
    val customerName: String,
    val customerPhone: String,
    val deliveryAddress: String,
    val items: List<OrderItemInput>,
    val courierReward: Long,
    val notes: String = "",
    val scheduledDeliveryAt: Long? = null,
    val deliveryMethod: String = "COURIER_DELIVERY",
    val customerId: String? = null
)
