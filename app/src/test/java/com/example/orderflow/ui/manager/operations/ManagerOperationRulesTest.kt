package com.example.orderflow.ui.manager.operations

import com.example.orderflow.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class ManagerOperationRulesTest {
    private val product = Product("p", "Test product", "A1", "Test", price = 1250)
    private val order = OrderDetails("o", "ORD-o", "Customer", "000", "Test address", emptyList(), 2500, 200,
        "m", null, OrderStatus.AVAILABLE, "", 0, null)
    private val unpaid = PaymentSummary(2500, 0, 2500, 0, 0, OrderPaymentStatus.UNPAID)
    private fun request(status: WithdrawalStatus, method: WithdrawalMethod = WithdrawalMethod.CASH, owner: String? = "m") =
        WithdrawalRequest("w", "c", "wallet", 500, method, status, managerId = owner, createdAt = 0)

    @Test fun exactUsdConversion() {
        assertEquals(1250L, ManagerOperationRules.cents("12.50"))
        assertEquals(1L, ManagerOperationRules.cents("0.01"))
        assertEquals(0L, ManagerOperationRules.cents("0"))
    }
    @Test fun invalidMoneyRejected() {
        listOf("", "-1", "1.001", "1,20", "1e2", "99999999999999999999999999").forEach {
            assertNull(ManagerOperationRules.cents(it))
        }
    }
    @Test fun totalUsesQuantityAndMinorUnits() {
        assertEquals(3750L, ManagerOperationRules.orderTotal(listOf(product), mapOf("p" to "3")))
    }
    @Test fun invalidQuantitiesRejected() {
        listOf("0", "-2", "10001", "1.5", "").forEach { assertNull(ManagerOperationRules.orderTotal(listOf(product), mapOf("p" to it))) }
        assertNull(ManagerOperationRules.orderTotal(listOf(product), emptyMap()))
    }
    @Test fun archivedAndMissingProductsRejected() {
        assertNull(ManagerOperationRules.orderTotal(listOf(product.copy(isActive = false)), mapOf("p" to "1")))
        assertNull(ManagerOperationRules.orderTotal(listOf(product), mapOf("missing" to "1")))
    }
    @Test fun overflowRejected() {
        assertNull(ManagerOperationRules.orderTotal(listOf(product.copy(price = Long.MAX_VALUE)), mapOf("p" to "2")))
    }
    @Test fun validOrderInputKeepsFeeSeparate() {
        val input = ManagerOperationRules.orderInput(" Customer ", "000", "Test", " Note ", "2.00", "", listOf(product), mapOf("p" to "2"))!!
        assertEquals("Customer", input.customerName)
        assertEquals(200L, input.courierReward)
        assertEquals(listOf(OrderItemInput("p", 2)), input.items)
        assertNull(input.scheduledDeliveryAt)
    }
    @Test fun invalidOrderInputRejected() {
        assertNull(ManagerOperationRules.orderInput("", "000", "Test", "", "2", "", listOf(product), mapOf("p" to "2")))
        assertNull(ManagerOperationRules.orderInput("C", "000", "Test", "", "26", "", listOf(product), mapOf("p" to "2")))
        assertNull(ManagerOperationRules.orderInput("C", "000", "Test", "", "1", "invalid", listOf(product), mapOf("p" to "2")))
    }
    @Test fun dateRequiresOffsetAndFuture() {
        val expected = 1893456000000L
        assertEquals(expected, ManagerOperationRules.date("2030-01-01T03:00:00+03:00"))
        assertNull(ManagerOperationRules.date("2030-01-01T03:00:00"))
        assertNull(ManagerOperationRules.futureDate("2030-01-01T00:00:00Z", expected))
        assertEquals(expected, ManagerOperationRules.futureDate("2030-01-01T00:00:00Z", expected - 1))
    }
    @Test fun cancellationRequiresUnpaidAvailableOrAccepted() {
        assertTrue(ManagerOperationRules.canCancel(order, unpaid))
        assertTrue(ManagerOperationRules.canCancel(order.copy(status = OrderStatus.ACCEPTED), unpaid))
        assertFalse(ManagerOperationRules.canCancel(order.copy(status = OrderStatus.ON_THE_WAY), unpaid))
        assertFalse(ManagerOperationRules.canCancel(order, unpaid.copy(paidAmount = 1)))
    }
    @Test fun paymentRulesPreventOverpaymentAndCancelledOrder() {
        assertEquals(2500L, ManagerOperationRules.paymentAmount("25", 2500))
        assertNull(ManagerOperationRules.paymentAmount("25.01", 2500))
        assertNull(ManagerOperationRules.paymentAmount("0", 2500))
        assertFalse(ManagerOperationRules.canPay(order.copy(status = OrderStatus.CANCELLED), unpaid))
        assertFalse(ManagerOperationRules.canPay(order, unpaid.copy(remainingAmount = 0)))
    }
    @Test fun pendingCashAndBankActionsDiffer() {
        assertEquals(setOf(WithdrawalAction.SCHEDULE, WithdrawalAction.REJECT), ManagerOperationRules.withdrawalActions(request(WithdrawalStatus.PENDING, owner = null), "m"))
        assertEquals(setOf(WithdrawalAction.PROCESS_BANK, WithdrawalAction.REJECT), ManagerOperationRules.withdrawalActions(request(WithdrawalStatus.PENDING, WithdrawalMethod.BANK_TRANSFER, null), "m"))
    }
    @Test fun scheduledCashAndRescheduleActions() {
        assertEquals(setOf(WithdrawalAction.RESCHEDULE, WithdrawalAction.START_CASH, WithdrawalAction.REJECT), ManagerOperationRules.withdrawalActions(request(WithdrawalStatus.SCHEDULED), "m"))
        assertEquals(setOf(WithdrawalAction.RESCHEDULE, WithdrawalAction.REJECT), ManagerOperationRules.withdrawalActions(request(WithdrawalStatus.RESCHEDULE_REQUESTED), "m"))
    }
    @Test fun processingAndTerminalActions() {
        assertEquals(setOf(WithdrawalAction.CONFIRM), ManagerOperationRules.withdrawalActions(request(WithdrawalStatus.PROCESSING), "m"))
        listOf(WithdrawalStatus.AWAITING_CONFIRMATION, WithdrawalStatus.COMPLETED, WithdrawalStatus.CANCELLED, WithdrawalStatus.REJECTED).forEach {
            assertTrue(ManagerOperationRules.withdrawalActions(request(it), "m").isEmpty())
        }
    }
    @Test fun anotherManagersRequestCannotBeChanged() {
        assertTrue(ManagerOperationRules.withdrawalActions(request(WithdrawalStatus.PROCESSING, owner = "other"), "m").isEmpty())
        assertTrue(ManagerOperationRules.withdrawalActions(request(WithdrawalStatus.PROCESSING).copy(managerConfirmedAt = 1), "m").isEmpty())
    }
    @Test fun unknownMutationResponseIsNotSafeToRetry() {
        assertTrue(uncertain(ApiResult.Failure("network")))
        assertTrue(uncertain(ApiResult.Failure("empty", 200)))
        assertTrue(uncertain(ApiResult.Failure("server", 500)))
        assertFalse(uncertain(ApiResult.Failure("conflict", 409)))
    }
}
