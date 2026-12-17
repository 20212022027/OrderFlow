package com.example.orderflow.ui.manager.operations

import com.example.orderflow.domain.model.*
import java.time.OffsetDateTime
import java.time.Instant
import java.math.BigDecimal

internal object ManagerOperationRules {
    fun cents(text: String): Long? {
        val value = text.trim()
        if (!value.matches(Regex("[0-9]+(\\.[0-9]{1,2})?"))) return null
        return runCatching { BigDecimal(value).movePointRight(2).longValueExact() }.getOrNull()
    }

    fun date(text: String): Long? = runCatching {
        OffsetDateTime.parse(text.trim()).toInstant().toEpochMilli()
    }.getOrNull()

    fun futureDate(text: String, now: Long = System.currentTimeMillis()): Long? = date(text)?.takeIf { it > now }

    fun orderTotal(products: List<Product>, quantities: Map<String, String>): Long? = runCatching {
        require(quantities.isNotEmpty() && quantities.size <= 100)
        quantities.entries.fold(0L) { sum, (id, raw) ->
            val product = products.single { it.id == id && it.isActive }
            val quantity = raw.trim().toInt()
            require(quantity in 1..10000 && product.price >= 0)
            Math.addExact(sum, Math.multiplyExact(product.price, quantity.toLong()))
        }
    }.getOrNull()

    const val MAX_REWARD_PERCENT = 20

    fun maxReward(total: Long): Long {
        require(total >= 0)
        return (total / 100) * MAX_REWARD_PERCENT + (total % 100) * MAX_REWARD_PERCENT / 100
    }

    fun validReward(total: Long, reward: Long): Boolean = total >= 0 && reward in 0..maxReward(total)

    fun orderInput(name: String, phone: String, address: String, notes: String,
                   reward: String, schedule: String, products: List<Product>, quantities: Map<String, String>): OrderInput? {
        val total = orderTotal(products, quantities) ?: return null
        val fee = cents(reward) ?: return null
        if (!validReward(total, fee) || name.trim().length !in 1..200 || phone.trim().length !in 1..30 ||
            address.trim().length !in 1..1000 || notes.trim().length > 5000) return null
        val scheduled = if (schedule.isBlank()) null else futureDate(schedule) ?: return null
        return OrderInput(name.trim(), phone.trim(), address.trim(), quantities.map { (id, q) ->
            OrderItemInput(id, q.trim().toInt())
        }, fee, notes.trim(), scheduled)
    }

    fun canCancel(order: OrderDetails, summary: PaymentSummary): Boolean =
        order.status in setOf(OrderStatus.AVAILABLE, OrderStatus.ACCEPTED) && summary.paidAmount == 0L

    fun canPay(order: OrderDetails, summary: PaymentSummary): Boolean =
        order.status != OrderStatus.CANCELLED && summary.remainingAmount > 0

    fun issueActions(order: OrderDetails, summary: PaymentSummary): Set<String> {
        if (order.deliveryMethod == "SELF_PICKUP" && order.status == OrderStatus.AVAILABLE && summary.remainingAmount == 0L) return setOf("PICKUP")
        if (order.status !in setOf(OrderStatus.ON_THE_WAY, OrderStatus.DELIVERED) || summary.remainingAmount <= 0L || summary.paymentIssueStatus !in setOf("OPEN", "REQUIRE_FULL", "REJECTED")) return emptySet()
        return buildSet {
            add("ACCEPTED")
            if (summary.paymentIssueStatus != "REQUIRE_FULL") add("REQUIRE_FULL")
            if (order.status != OrderStatus.DELIVERED && summary.paymentIssueStatus != "REJECTED") add("REJECTED")
        }
    }

    fun receivedAmount(raw: String, summary: PaymentSummary): Long? = cents(raw)?.takeIf { summary.remainingAmount > 0 && it > 0 && it <= Long.MAX_VALUE - summary.paidAmount }

    fun paymentAmount(raw: String, remaining: Long): Long? = cents(raw)?.takeIf { it in 1..remaining }

    fun withdrawalActions(request: WithdrawalRequest, managerId: String): Set<WithdrawalAction> {
        if (request.managerId != null && request.managerId != managerId) return emptySet()
        if (request.managerConfirmedAt != null || request.courierConfirmedAt != null) return emptySet()
        val result = linkedSetOf<WithdrawalAction>()
        val state = request.status
        if (state == WithdrawalStatus.PENDING) {
            result.add(if (request.method == WithdrawalMethod.CASH) WithdrawalAction.SCHEDULE else WithdrawalAction.PROCESS_BANK)
        }
        if (request.method == WithdrawalMethod.CASH && state in setOf(WithdrawalStatus.SCHEDULED, WithdrawalStatus.RESCHEDULED, WithdrawalStatus.RESCHEDULE_REQUESTED)) {
            result.add(WithdrawalAction.RESCHEDULE)
            if (state != WithdrawalStatus.RESCHEDULE_REQUESTED && request.managerId == managerId) result.add(WithdrawalAction.START_CASH)
        }
        if (state == WithdrawalStatus.PROCESSING && request.managerId == managerId) result.add(WithdrawalAction.CONFIRM)
        if (state in setOf(WithdrawalStatus.PENDING, WithdrawalStatus.SCHEDULED, WithdrawalStatus.RESCHEDULED, WithdrawalStatus.RESCHEDULE_REQUESTED)) result.add(WithdrawalAction.REJECT)
        return result
    }

    fun meeting(date: String, location: String, note: String): WithdrawalMeetingInput? {
        val scheduled = futureDate(date) ?: return null
        if (location.trim().length > 200 || note.trim().length > 1000) return null
        return WithdrawalMeetingInput(scheduled, location.trim().ifBlank { null }, note.trim())
    }
}

internal enum class WithdrawalAction(val label: String) {
    SCHEDULE("Schedule meeting"), RESCHEDULE("Reschedule meeting"), START_CASH("Start cash payment"),
    PROCESS_BANK("Start bank processing"), CONFIRM("Confirm payment sent"), REJECT("Reject request")
}

internal fun quantityStep(raw: String, delta: Int): String = ((raw.toIntOrNull() ?: 1).coerceIn(1, 10000) + delta.coerceIn(-1,1)).coerceIn(1,10000).toString()
