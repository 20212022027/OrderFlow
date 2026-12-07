package com.example.orderflow.domain.model

data class Order(
    val id: String,
    val orderNumber: String,
    val customerName: String,
    val customerPhone: String,
    val deliveryAddress: String,
    val items: List<OrderItem>,
    val payments: List<Payment> = emptyList(),
    val courierReward: Long,
    val managerId: String,
    val courierId: String? = null,
    val status: OrderStatus = OrderStatus.AVAILABLE,
    val notes: String = "",
    val createdAt: Long,
    val scheduledDeliveryAt: Long? = null,
    val acceptedAt: Long? = null,
    val deliveredAt: Long? = null
) {
    val totalAmount: Long
        get() = items.sumOf { it.totalPrice }

    val paidAmount: Long
        get() = payments.sumOf { it.amount }

    val remainingAmount: Long
        get() = totalAmount - paidAmount

    val cashPaid: Long
        get() = payments
            .filter { it.method == PaymentMethod.CASH }
            .sumOf { it.amount }

    val cardPaid: Long
        get() = payments
            .filter { it.method == PaymentMethod.CARD }
            .sumOf { it.amount }

    val netRevenue: Long
        get() = totalAmount - courierReward
}
