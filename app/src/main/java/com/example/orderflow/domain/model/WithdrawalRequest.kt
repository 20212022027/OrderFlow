
package com.example.orderflow.domain.model

data class WithdrawalRequest(
    val id: String,
    val courierId: String,
    val walletId: String,
    val amount: Long,
    val method: WithdrawalMethod,
    val status: WithdrawalStatus = WithdrawalStatus.PENDING,
    val transferDetails: String? = null,
    val scheduledAt: Long? = null,
    val meetingLocation: String? = null,
    val managerId: String? = null,
    val managerNote: String = "",
    val rescheduleReason: String? = null,
    val rejectionReason: String? = null,
    val createdAt: Long,
    val updatedAt: Long? = null,
    val managerConfirmedAt: Long? = null,
    val courierConfirmedAt: Long? = null,
    val completedAt: Long? = null
)

enum class WithdrawalMethod {
    CASH,
    BANK_TRANSFER
}
