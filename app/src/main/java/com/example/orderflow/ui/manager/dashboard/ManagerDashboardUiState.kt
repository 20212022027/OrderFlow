
package com.example.orderflow.ui.manager.dashboard

import com.example.orderflow.domain.model.OrderDetails
import com.example.orderflow.domain.model.OrderStatus

data class ManagerDashboardData(
    val orders: List<OrderDetails>,
    val activeProductCount: Int,
    val totalOrderValue: Long
) {

    val totalOrders: Int
        get() = orders.size

    val availableOrders: Int
        get() = orders.count {
            it.status == OrderStatus.AVAILABLE
        }

    val acceptedOrders: Int
        get() = orders.count {
            it.status == OrderStatus.ACCEPTED
        }

    val inDeliveryOrders: Int
        get() = orders.count {
            it.status == OrderStatus.ON_THE_WAY
        }

    val deliveredOrders: Int
        get() = orders.count {
            it.status == OrderStatus.DELIVERED
        }

    val cancelledOrders: Int
        get() = orders.count {
            it.status == OrderStatus.CANCELLED
        }

    val recentOrders: List<OrderDetails>
        get() = orders
            .sortedByDescending { it.createdAt }
            .take(5)
}


data class ManagerDashboardUiState(
    val isLoading: Boolean = true,
    val data: ManagerDashboardData? = null,
    val errorMessage: String? = null,
    val financialData: ManagerDashboardFinancialData? = null,
    val financialErrorMessage: String? = null
)
