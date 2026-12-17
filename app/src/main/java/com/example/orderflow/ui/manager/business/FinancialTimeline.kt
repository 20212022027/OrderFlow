package com.example.orderflow.ui.manager.business

import com.example.orderflow.data.remote.api.AuditEvent
import com.example.orderflow.utils.DisplayDateTime
import java.time.LocalDate
import java.time.ZoneId

/** The API returns a globally ordered page (created_at DESC, id ASC).
 * Keep that order, including ties, instead of sorting by display time or category. */
internal fun financialDays(events: List<AuditEvent>, zone: ZoneId = ZoneId.systemDefault()): Map<String, List<AuditEvent>> =
    events.groupBy { DisplayDateTime.dayText(it.date, zone) }

internal fun financialDayTitle(day: String, today: LocalDate): String = when (day) {
    today.toString() -> "Today · $day"
    today.minusDays(1).toString() -> "Yesterday · $day"
    else -> day
}

internal fun financialEventTitle(e: AuditEvent): String = when (e.type) {
    "PAYMENT" -> when (e.detail) {
        "CASH" -> "Cash payment"
        "CARD" -> "Card payment"
        else -> "Customer payment"
    }
    "EARNING" -> "Courier reward"
    "WITHDRAWAL" -> when (e.newStatus) {
        "PENDING" -> "Withdrawal requested"
        "SCHEDULED" -> "Withdrawal scheduled"
        "RESCHEDULE_REQUESTED" -> "Reschedule requested"
        "RESCHEDULED" -> "Meeting rescheduled"
        "PROCESSING" -> "Withdrawal processing"
        "AWAITING_CONFIRMATION" -> "Awaiting confirmation"
        "COMPLETED" -> "Withdrawal completed"
        "REJECTED" -> "Withdrawal rejected"
        "CANCELLED" -> "Withdrawal cancelled"
        else -> "Withdrawal update"
    }
    "PAYMENT_ISSUE" -> "Payment adjustment"
    else -> e.type.replace('_', ' ')
}
