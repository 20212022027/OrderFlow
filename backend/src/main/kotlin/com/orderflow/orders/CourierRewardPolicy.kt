package com.orderflow.orders

internal object CourierRewardPolicy {
    const val MAX_PERCENT = 20

    fun maximum(total: Long): Long {
        require(total >= 0)
        return (total / 100) * MAX_PERCENT + (total % 100) * MAX_PERCENT / 100
    }

    fun allows(total: Long, reward: Long): Boolean = total >= 0 && reward in 0..maximum(total)
}
