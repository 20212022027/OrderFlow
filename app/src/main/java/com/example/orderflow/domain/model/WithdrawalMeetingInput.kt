
package com.example.orderflow.domain.model

data class WithdrawalMeetingInput(
    val scheduledAt: Long,
    val meetingLocation: String? = null,
    val managerNote: String? = null
)
