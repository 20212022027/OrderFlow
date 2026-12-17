package com.example.orderflow.ui.manager.business

import com.example.orderflow.data.remote.api.AuditEvent
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class FinancialTimelineTest {
    private val utc = ZoneOffset.UTC
    private fun event(id: String, type: String, date: String, detail: String = "", status: String? = null) =
        AuditEvent(id, type, date, 100L, null, null, null, "REF", detail, newStatus = status)

    @Test fun mixedCategoriesKeepChronologicalServerOrder() {
        val rows = listOf(
            event("1", "PAYMENT", "2026-12-17T18:05:00Z", "CASH"),
            event("2", "WITHDRAWAL", "2026-12-17T17:42:00Z", status = "COMPLETED"),
            event("3", "EARNING", "2026-12-17T16:30:00Z"),
            event("4", "PAYMENT", "2026-12-17T15:20:00Z", "CARD"))
        assertEquals(listOf("2026-12-17"), financialDays(rows, utc).keys.toList())
        assertEquals(rows, financialDays(rows, utc).values.single())
    }

    @Test fun dayGroupsFollowLocalTime() {
        val rows = listOf(
            event("1", "EARNING", "2026-12-17 21:05:00+00"),
            event("2", "PAYMENT", "2026-12-17 20:55:00+00"))
        assertEquals(listOf("2026-12-18", "2026-12-17"), financialDays(rows, ZoneOffset.ofHours(3)).keys.toList())
    }

    @Test fun sameMinuteAndExactTimestampTiesKeepServerOrder() {
        val rows = listOf(event("a", "WITHDRAWAL", "2026-12-17T10:30:59.000001Z"),
            event("b", "PAYMENT", "2026-12-17T10:30:59.000001Z"),
            event("c", "EARNING", "2026-12-17T10:30:01Z"))
        assertEquals(rows, financialDays(rows, utc).values.single())
    }

    @Test fun emptyPageStaysEmpty() {
        assertEquals(emptyMap<String, List<AuditEvent>>(), financialDays(emptyList(), utc))
    }

    @Test fun eventTitlesDescribeActualPaymentAndWithdrawalState() {
        assertEquals("Cash payment", financialEventTitle(event("1", "PAYMENT", "", "CASH")))
        assertEquals("Card payment", financialEventTitle(event("2", "PAYMENT", "", "CARD")))
        assertEquals("Withdrawal requested", financialEventTitle(event("3", "WITHDRAWAL", "", status = "PENDING")))
        assertEquals("Withdrawal completed", financialEventTitle(event("4", "WITHDRAWAL", "", status = "COMPLETED")))
        assertEquals("Withdrawal update", financialEventTitle(event("5", "WITHDRAWAL", "")))
        assertEquals("Payment adjustment", financialEventTitle(event("6", "PAYMENT_ISSUE", "")))
    }

    @Test fun dateHeadersKeepExplicitDates() {
        val today = LocalDate.parse("2026-12-17")
        assertEquals("Today · 2026-12-17", financialDayTitle("2026-12-17", today))
        assertEquals("Yesterday · 2026-12-16", financialDayTitle("2026-12-16", today))
        assertEquals("2026-12-15", financialDayTitle("2026-12-15", today))
        assertEquals("Not recorded", financialDayTitle("Not recorded", today))
    }
}
