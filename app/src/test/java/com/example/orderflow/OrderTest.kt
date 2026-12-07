
package com.example.orderflow

import com.example.orderflow.domain.model.Order
import com.example.orderflow.domain.model.OrderItem
import com.example.orderflow.domain.model.Payment
import com.example.orderflow.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderTest {

    private val order = Order(
        id = "1",
        orderNumber = "1001",
        customerName = "Test Customer",
        customerPhone = "123456789",
        deliveryAddress = "Test Address",
        items = listOf(
            OrderItem(
                id = "1",
                productId = "101",
                productName = "Product A",
                quantity = 2,
                unitPrice = 5000
            ),
            OrderItem(
                id = "2",
                productId = "102",
                productName = "Product B",
                quantity = 1,
                unitPrice = 5000
            )
        ),
        payments = listOf(
            Payment(
                id = "1",
                orderId = "1",
                amount = 5000,
                method = PaymentMethod.CASH,
                receivedByUserId = "manager1",
                createdAt = 0L
            ),
            Payment(
                id = "2",
                orderId = "1",
                amount = 3000,
                method = PaymentMethod.CARD,
                receivedByUserId = "manager1",
                createdAt = 0L
            )
        ),
        courierReward = 1000,
        managerId = "manager1",
        createdAt = 0L
    )

    @Test
    fun calculateTotalAmount() {
        assertEquals(15000L, order.totalAmount)
    }

    @Test
    fun calculatePaidAmount() {
        assertEquals(8000L, order.paidAmount)
    }

    @Test
    fun calculateRemainingAmount() {
        assertEquals(7000L, order.remainingAmount)
    }

    @Test
    fun calculateCashPaid() {
        assertEquals(5000L, order.cashPaid)
    }

    @Test
    fun calculateCardPaid() {
        assertEquals(3000L, order.cardPaid)
    }

    @Test
    fun calculateNetRevenue() {
        assertEquals(14000L, order.netRevenue)
    }
}
