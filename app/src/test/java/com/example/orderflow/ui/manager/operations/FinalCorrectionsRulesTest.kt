package com.example.orderflow.ui.manager.operations

import com.example.orderflow.push.pushCopy
import com.example.orderflow.push.PushRules
import org.junit.Test
import org.junit.Assert.*

class FinalCorrectionsRulesTest {
    @Test fun quantityIsBounded() {
        assertEquals("1", quantityStep("1", -1))
        assertEquals("3", quantityStep("2", 1))
        assertEquals("10000", quantityStep("10000", 1))
        assertEquals("2", quantityStep("", 1))
    }
    @Test fun pushEventsHaveDifferentCopy() {
        val types = listOf("NEW_ORDER", "ORDER_UPDATED", "ORDER_ACCEPTED", "DELIVERY_STARTED", "ORDER_DELIVERED", "PAYMENT_RECEIVED", "WITHDRAWAL_COMPLETED", "PAYMENT_ISSUE", "PAYMENT_ISSUE_DECISION")
        assertEquals(types.size, types.map { pushCopy(it).first }.toSet().size)
        assertEquals("OrderFlow update", pushCopy(null).first)
    }
    @Test fun renewalKeepsSessionBinding() {
        val sid = "b6d05546-3396-4196-8f0f-6b47b7727ace"
        fun token(exp: Long) = "header." + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sid\":\"$sid\",\"exp\":$exp}".toByteArray()) + ".signature"
        assertEquals(PushRules.binding(token(1)), PushRules.binding(token(2)))
        assertNotEquals(PushRules.binding(token(1)), PushRules.binding("different-login"))
    }
    @Test fun deliveryDateHasNoDisplayedTime() {
        val date = java.time.LocalDate.of(2027, 1, 5)
        val instant = java.time.OffsetDateTime.parse(deliveryDateValue(date)).toInstant().toEpochMilli()
        assertEquals("2027-01-05", deliveryDateLabel(instant))
        assertEquals("Not scheduled", deliveryDateLabel(null))
    }
}
