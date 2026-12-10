
package com.example.orderflow.domain.model

data class WithdrawalActionResult(
    val withdrawalId: String,
    val status: WithdrawalStatus,
    val message: String
)
