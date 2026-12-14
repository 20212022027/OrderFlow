
package com.example.orderflow.domain.model

data class OrderDetails(
    val id: String,
    val orderNumber: String,
    val customerName: String,
    val customerPhone: String,
    val deliveryAddress: String,
    val items: List<OrderItem>,
    val totalAmount: Long,
    val courierReward: Long,
    val managerId: String,
    val courierId: String?,
    val status: OrderStatus,
    val notes: String,
    val createdAt: Long,
    val scheduledDeliveryAt: Long?,
    val courierFirstName: String? = null,
    val courierLastName: String? = null,
    val deliveryMethod: String = "COURIER_DELIVERY"
) {

    val netRevenue: Long
        get() = totalAmount - courierReward
}
