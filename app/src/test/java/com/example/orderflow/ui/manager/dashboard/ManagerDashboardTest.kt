
package com.example.orderflow.ui.manager.dashboard

import com.example.orderflow.domain.model.OrderDetails
import com.example.orderflow.domain.model.OrderStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagerDashboardTest {

    @Test
    fun emptyDashboardReturnsZeroStatistics() {

        val data = ManagerDashboardData(
            orders = emptyList(),
            activeProductCount = 0,
            totalOrderValue = 0L
        )

        assertEquals(0, data.totalOrders)
        assertEquals(0, data.availableOrders)
        assertEquals(0, data.acceptedOrders)
        assertEquals(0, data.inDeliveryOrders)
        assertEquals(0, data.deliveredOrders)
        assertEquals(0, data.cancelledOrders)
        assertEquals(0, data.activeProductCount)
        assertEquals(0L, data.totalOrderValue)
        assertTrue(data.recentOrders.isEmpty())
    }

    @Test
    fun orderStatisticsCountStatusesCorrectly() {

        val orders = listOf(
            createOrder(1, OrderStatus.AVAILABLE),
            createOrder(2, OrderStatus.AVAILABLE),
            createOrder(3, OrderStatus.ACCEPTED),
            createOrder(4, OrderStatus.ON_THE_WAY),
            createOrder(5, OrderStatus.DELIVERED),
            createOrder(6, OrderStatus.CANCELLED)
        )

        val data = ManagerDashboardData(
            orders = orders,
            activeProductCount = 3,
            totalOrderValue = 75000L
        )

        assertEquals(6, data.totalOrders)
        assertEquals(2, data.availableOrders)
        assertEquals(1, data.acceptedOrders)
        assertEquals(1, data.inDeliveryOrders)
        assertEquals(1, data.deliveredOrders)
        assertEquals(1, data.cancelledOrders)
    }

    @Test
    fun recentOrdersReturnsLatestFiveOrders() {

        val orders = (1..10).map {
            createOrder(it, OrderStatus.AVAILABLE)
        }

        val data = ManagerDashboardData(
            orders = orders,
            activeProductCount = 1,
            totalOrderValue = 150000L
        )

        assertEquals(5, data.recentOrders.size)

        assertEquals(
            listOf("10", "9", "8", "7", "6"),
            data.recentOrders.map { it.id }
        )
    }

    @Test
    fun expectedManagerShareIsCalculatedCorrectly() {

        val data = createFinancialData()

        assertEquals(
            10750L,
            data.expectedManagerShare
        )
    }

    @Test
    fun partialPaymentProgressIsCorrect() {

        val data = createFinancialData().copy(
            totalOrderValue = 10000L,
            paidAmount = 7500L,
            remainingAmount = 2500L,
            cashPaid = 5000L,
            cardPaid = 2500L
        )

        assertEquals(
            0.75f,
            data.paymentProgress,
            0.0001f
        )
    }

    @Test
    fun fullyPaidOrderReturnsCompleteProgress() {

        val data = createFinancialData().copy(
            totalOrderValue = 10000L,
            paidAmount = 10000L,
            remainingAmount = 0L,
            cashPaid = 10000L,
            cardPaid = 0L
        )

        assertEquals(
            1f,
            data.paymentProgress,
            0.0001f
        )
    }

    @Test
    fun unpaidOrderReturnsZeroProgress() {

        val data = createFinancialData().copy(
            paidAmount = 0L,
            remainingAmount = 12450L,
            cashPaid = 0L,
            cardPaid = 0L
        )

        assertEquals(
            0f,
            data.paymentProgress,
            0.0001f
        )
    }

    @Test
    fun emptyFinancialDataDoesNotDivideByZero() {

        val data = ManagerDashboardFinancialData(
            orderCount = 0,
            totalOrderValue = 0L,
            paidAmount = 0L,
            remainingAmount = 0L,
            cashPaid = 0L,
            cardPaid = 0L,
            courierRewards = 0L,
            earnedCourierRewards = 0L
        )

        assertEquals(0L, data.expectedManagerShare)

        assertEquals(
            0f,
            data.paymentProgress,
            0.0001f
        )
    }

    private fun createFinancialData():
            ManagerDashboardFinancialData {

        return ManagerDashboardFinancialData(
            orderCount = 6,
            totalOrderValue = 12450L,
            paidAmount = 10000L,
            remainingAmount = 2450L,
            cashPaid = 7500L,
            cardPaid = 2500L,
            courierRewards = 1700L,
            earnedCourierRewards = 750L
        )
    }

    private fun createOrder(
        number: Int,
        status: OrderStatus
    ): OrderDetails {

        return OrderDetails(
            id = number.toString(),
            orderNumber = "ORD-$number",
            customerName = "Test Customer",
            customerPhone = "000000000",
            deliveryAddress = "Test Address",
            items = emptyList(),
            totalAmount = 15000L,
            courierReward = 1000L,
            managerId = "test-manager",
            courierId = null,
            status = status,
            notes = "",
            createdAt = number.toLong() * 1000L,
            scheduledDeliveryAt = null
        )
    }
}
