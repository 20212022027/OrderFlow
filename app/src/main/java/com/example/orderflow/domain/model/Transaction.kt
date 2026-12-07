
package com.example.orderflow.domain.model

data class Transaction(
    val id: String,
    val walletId: String,
    val courierId: String,
    val type: TransactionType,
    val amount: Long,
    val orderId: String? = null,
    val withdrawalRequestId: String? = null,
    val description: String = "",
    val createdAt: Long
)

enum class TransactionType {
    EARNING,
    WITHDRAWAL
}
