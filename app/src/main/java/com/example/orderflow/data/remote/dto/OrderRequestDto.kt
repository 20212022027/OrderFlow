
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.OrderInput
import java.time.Instant

@Keep
data class CreateOrderItemRequestDto(
    @SerializedName("productId")
    val productId: String,

    @SerializedName("quantity")
    val quantity: Int
)

@Keep
data class CreateOrderRequestDto(
    @SerializedName("customerName")
    val customerName: String,

    @SerializedName("customerPhone")
    val customerPhone: String,

    @SerializedName("deliveryAddress")
    val deliveryAddress: String,

    @SerializedName("items")
    val items: List<CreateOrderItemRequestDto>,

    @SerializedName("courierReward")
    val courierReward: Long,

    @SerializedName("notes")
    val notes: String,

    @SerializedName("scheduledDeliveryAt")
    val scheduledDeliveryAt: String?,

    @SerializedName("deliveryMethod")
    val deliveryMethod: String = "COURIER_DELIVERY",
    @SerializedName("customerId") val customerId: String? = null
)

fun OrderInput.toRequestDto(): CreateOrderRequestDto {

    return CreateOrderRequestDto(
        customerName = customerName.trim(),
        customerPhone = customerPhone.trim(),
        deliveryAddress = deliveryAddress.trim(),

        items = items.map { item ->
            CreateOrderItemRequestDto(
                productId = item.productId,
                quantity = item.quantity
            )
        },

        courierReward = courierReward,
        notes = notes.trim(),

        scheduledDeliveryAt =
            scheduledDeliveryAt?.let {
                Instant.ofEpochMilli(it).toString()
            },
        deliveryMethod = deliveryMethod,
        customerId = customerId
    )
}
