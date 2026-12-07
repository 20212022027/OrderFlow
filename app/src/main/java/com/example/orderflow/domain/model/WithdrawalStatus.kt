
package com.example.orderflow.domain.model

enum class WithdrawalStatus {
    PENDING,
    SCHEDULED,
    RESCHEDULE_REQUESTED,
    RESCHEDULED,
    PROCESSING,
    AWAITING_CONFIRMATION,
    COMPLETED,
    REJECTED,
    CANCELLED
}
