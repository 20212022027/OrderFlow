package com.example.orderflow.ui.courier.operations
import com.example.orderflow.domain.model.*
import com.example.orderflow.ui.manager.operations.ManagerOperationRules

internal object CourierOperationRules {
    fun orderActions(status: OrderStatus): Set<CourierOrderAction> = when(status) {
        OrderStatus.AVAILABLE -> setOf(CourierOrderAction.ACCEPT)
        OrderStatus.ACCEPTED -> setOf(CourierOrderAction.RELEASE, CourierOrderAction.START)
        OrderStatus.ON_THE_WAY -> setOf(CourierOrderAction.COMPLETE)
        else -> emptySet()
    }
    fun visibleOrderActions(status: OrderStatus, summary: PaymentSummary?, uncertainPayment: Boolean): Set<CourierOrderAction> =
        orderActions(status).filterTo(linkedSetOf()) { action ->
            action != CourierOrderAction.ACCEPT && (action != CourierOrderAction.COMPLETE ||
                (!uncertainPayment && summary != null && !(summary.remainingAmount > 0 && summary.paymentIssueStatus in setOf("OPEN", "REQUIRE_FULL", "REJECTED"))))
        }
    fun canPay(status: OrderStatus, remaining: Long) = status in setOf(OrderStatus.ON_THE_WAY, OrderStatus.DELIVERED) && remaining > 0
    fun amount(raw: String, max: Long) = ManagerOperationRules.paymentAmount(raw, max)
    fun withdrawalValid(raw: String, available: Long, method: WithdrawalMethod, details: String) = amount(raw, available) != null &&
        (if (method == WithdrawalMethod.CASH) details.isBlank() else details.trim().length in 1..1000)
    fun reasonValid(reason: String) = reason.trim().length in 1..1000
    fun withdrawalActions(w: WithdrawalRequest): Set<CourierWithdrawalAction> {
        if (w.courierConfirmedAt != null) return emptySet()
        if (w.status == WithdrawalStatus.AWAITING_CONFIRMATION && w.managerConfirmedAt != null) return setOf(CourierWithdrawalAction.CONFIRM)
        if (w.managerConfirmedAt != null) return emptySet()
        val result = linkedSetOf<CourierWithdrawalAction>()
        if (w.method == WithdrawalMethod.CASH && w.status in setOf(WithdrawalStatus.SCHEDULED, WithdrawalStatus.RESCHEDULED)) result.add(CourierWithdrawalAction.RESCHEDULE)
        if (w.status in setOf(WithdrawalStatus.PENDING, WithdrawalStatus.SCHEDULED, WithdrawalStatus.RESCHEDULE_REQUESTED, WithdrawalStatus.RESCHEDULED)) result.add(CourierWithdrawalAction.CANCEL)
        return result
    }
    fun uncertain(failure: ApiResult.Failure) = failure.statusCode == null || (failure.statusCode ?: 0) in 200..299 || (failure.statusCode ?: 0) >= 500
}
