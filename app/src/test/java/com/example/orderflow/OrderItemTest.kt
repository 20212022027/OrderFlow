
package com.example.orderflow

import com.example.orderflow.domain.model.OrderItem
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderItemTest {

    @Test
    fun calculateTotalPrice() {
        val item = OrderItem(
            id = "1",
            productId = "101",
            productName = "Test Product",
            quantity = 3,
            unitPrice = 1500
        )

        assertEquals(4500L, item.totalPrice)
    }

    @Test
    fun calculateTotalPriceWithCents() {
        val item = OrderItem(
            id = "2",
            productId = "102",
            productName = "Test Product 2",
            quantity = 2,
            unitPrice = 1299
        )

        assertEquals(2598L, item.totalPrice)
    }
}
