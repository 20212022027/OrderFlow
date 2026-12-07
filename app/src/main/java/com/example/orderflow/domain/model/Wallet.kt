package com.example.orderflow.domain.model

data class Wallet(
    val id: String,
    val courierId: String,
    val totalEarnings: Long = 0,
    val totalWithdrawn: Long = 0,
    val reservedBalance: Long = 0
) {
    val balance: Long
        get() = totalEarnings - totalWithdrawn

    val availableBalance: Long
        get() = balance - reservedBalance
}
