
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.OrderDetails
import com.example.orderflow.domain.model.OrderItem
import com.example.orderflow.domain.model.OrderStatus
import java.time.OffsetDateTime

@Keep
data class OrderItemDto(
    @SerializedName("id")
    val id: String?,

    @SerializedName("productId")
    val productId: String?,

    @SerializedName("productName")
    val productName: String?,

    @SerializedName("quantity")
    val quantity: Int?,

    @SerializedName("unitPrice")
    val unitPrice: Long?,

    @SerializedName("totalPrice")
    val totalPrice: Long?
)

@Keep
data class OrderDto(
    @SerializedName("id")
    val id: String?,

    @SerializedName("orderNumber")
    val orderNumber: String?,

    @SerializedName("customerName")
    val customerName: String?,

    @SerializedName("customerPhone")
    val customerPhone: String?,

    @SerializedName("deliveryAddress")
    val deliveryAddress: String?,

    @SerializedName("items")
    val items: List<OrderItemDto>?,

    @SerializedName("totalAmount")
    val totalAmount: Long?,

    @SerializedName("courierReward")
    val courierReward: Long?,

    @SerializedName("managerId")
    val managerId: String?,

    @SerializedName("courierId")
    val courierId: String?,

    @SerializedName("status")
    val status: String?,

    @SerializedName("notes")
    val notes: String?,

    @SerializedName("createdAt")
    val createdAt: String?,

    @SerializedName("scheduledDeliveryAt")
    val scheduledDeliveryAt: String?,

    @SerializedName("courierFirstName")
    val courierFirstName: String? = null,

    @SerializedName("courierLastName")
    val courierLastName: String? = null,

    @SerializedName("deliveryMethod")
    val deliveryMethod: String? = null
)

@Keep
data class OrderActionResponseDto(
    @SerializedName("orderId")
    val orderId: String?,

    @SerializedName("status")
    val status: String?,

    @SerializedName("message")
    val message: String?
)

fun OrderItemDto.toDomain(): OrderItem {

    val item = OrderItem(
        id = requireNotNull(id),
        productId = requireNotNull(productId),
        productName = requireNotNull(productName),
        quantity = requireNotNull(quantity),
        unitPrice = requireNotNull(unitPrice)
    )

    require(item.quantity > 0)
    require(item.unitPrice >= 0)

    require(
        Math.multiplyExact(
            item.unitPrice,
            item.quantity.toLong()
        ) == requireNotNull(totalPrice)
    )

    return item
}

fun OrderDto.toDomain(): OrderDetails {

    val orderItems = requireNotNull(items).map {
        it.toDomain()
    }

    val calculatedTotal = orderItems.fold(0L) { total, item ->
        Math.addExact(total, item.totalPrice)
    }

    require(calculatedTotal == requireNotNull(totalAmount))

    return OrderDetails(
        id = requireNotNull(id),
        orderNumber = requireNotNull(orderNumber),
        customerName = requireNotNull(customerName),
        customerPhone = requireNotNull(customerPhone),
        deliveryAddress = requireNotNull(deliveryAddress),
        items = orderItems,
        totalAmount = calculatedTotal,
        courierReward = requireNotNull(courierReward),
        managerId = requireNotNull(managerId),
        courierId = courierId,
        status = OrderStatus.valueOf(
            requireNotNull(status)
        ),
        notes = requireNotNull(notes),
        createdAt = OffsetDateTime
            .parse(requireNotNull(createdAt))
            .toInstant()
            .toEpochMilli(),
        scheduledDeliveryAt = scheduledDeliveryAt?.let {
            OffsetDateTime.parse(it)
                .toInstant()
                .toEpochMilli()
        },
        courierFirstName = courierFirstName,
        courierLastName = courierLastName,
        deliveryMethod = (deliveryMethod ?: "COURIER_DELIVERY").also { require(it in setOf("COURIER_DELIVERY", "SELF_PICKUP")) }
    )
}
