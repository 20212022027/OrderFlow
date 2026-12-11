
package com.example.orderflow.ui.manager.dashboard

data class ManagerDashboardFinancialData(
    val orderCount: Int,
    val totalOrderValue: Long,
    val paidAmount: Long,
    val remainingAmount: Long,
    val cashPaid: Long,
    val cardPaid: Long,
    val courierRewards: Long,
    val earnedCourierRewards: Long
) {

    val expectedManagerShare: Long
        get() = totalOrderValue - courierRewards

    val paymentProgress: Float
        get() {

            if (totalOrderValue == 0L) {
                return 0f
            }

            return (
                    paidAmount.toDouble() /
                            totalOrderValue.toDouble()
                    ).toFloat().coerceIn(0f, 1f)
        }
}
