package com.example.orderflow.ui.courier.operations

import com.example.orderflow.domain.model.*
import com.example.orderflow.data.remote.dto.*
import org.junit.Assert.*
import org.junit.Test

class CourierOperationRulesTest {
    private fun request(status: WithdrawalStatus, method: WithdrawalMethod = WithdrawalMethod.CASH, manager: Long? = null, courier: Long? = null) = WithdrawalRequest("req", "courier", "wallet", 500, method, status, createdAt = 1L, managerConfirmedAt = manager, courierConfirmedAt = courier)
    @Test fun availableOnlyAccept() = assertEquals(setOf(CourierOrderAction.ACCEPT), CourierOperationRules.orderActions(OrderStatus.AVAILABLE))
    @Test fun acceptedReleaseOrStart() = assertEquals(setOf(CourierOrderAction.RELEASE, CourierOrderAction.START), CourierOperationRules.orderActions(OrderStatus.ACCEPTED))
    @Test fun onWayOnlyComplete() = assertEquals(setOf(CourierOrderAction.COMPLETE), CourierOperationRules.orderActions(OrderStatus.ON_THE_WAY))
    @Test fun terminalOrderNoActions() { assertTrue(CourierOperationRules.orderActions(OrderStatus.DELIVERED).isEmpty()); assertTrue(CourierOperationRules.orderActions(OrderStatus.CANCELLED).isEmpty()) }
    @Test fun paymentStates() { assertFalse(CourierOperationRules.canPay(OrderStatus.ACCEPTED, 100)); assertFalse(CourierOperationRules.canPay(OrderStatus.CANCELLED, 100)); assertTrue(CourierOperationRules.canPay(OrderStatus.ON_THE_WAY, 100)); assertTrue(CourierOperationRules.canPay(OrderStatus.DELIVERED, 100)); assertFalse(CourierOperationRules.canPay(OrderStatus.DELIVERED, 0)) }
    @Test fun amountExactCents() { assertEquals(1234L, CourierOperationRules.amount("12.34", 1234L)!!); assertNull(CourierOperationRules.amount("12.345", 99999)); assertNull(CourierOperationRules.amount("0", 100)); assertNull(CourierOperationRules.amount("1.01", 100)); assertNull(CourierOperationRules.amount("-1", 100)) }
    @Test fun cashRequiresNoBankDetails() { assertTrue(CourierOperationRules.withdrawalValid("5", 500, WithdrawalMethod.CASH, "")); assertFalse(CourierOperationRules.withdrawalValid("5", 500, WithdrawalMethod.CASH, "account")) }
    @Test fun bankRequiresDetails() { assertFalse(CourierOperationRules.withdrawalValid("5", 500, WithdrawalMethod.BANK_TRANSFER, " ")); assertTrue(CourierOperationRules.withdrawalValid("5", 500, WithdrawalMethod.BANK_TRANSFER, "TEST ACCOUNT")); assertFalse(CourierOperationRules.withdrawalValid("5", 500, WithdrawalMethod.BANK_TRANSFER, "a".repeat(1001))) }
    @Test fun withdrawalCannotExceedAvailable() { assertFalse(CourierOperationRules.withdrawalValid("5.01", 500, WithdrawalMethod.CASH, "")); assertFalse(CourierOperationRules.withdrawalValid("0", 500, WithdrawalMethod.CASH, "")) }
    @Test fun pendingMayCancel() = assertEquals(setOf(CourierWithdrawalAction.CANCEL), CourierOperationRules.withdrawalActions(request(WithdrawalStatus.PENDING)))
    @Test fun scheduledCashMayRescheduleOrCancel() { for (state in listOf(WithdrawalStatus.SCHEDULED, WithdrawalStatus.RESCHEDULED)) assertEquals(setOf(CourierWithdrawalAction.RESCHEDULE, CourierWithdrawalAction.CANCEL), CourierOperationRules.withdrawalActions(request(state))) }
    @Test fun rescheduleRequestedMayCancel() = assertEquals(setOf(CourierWithdrawalAction.CANCEL), CourierOperationRules.withdrawalActions(request(WithdrawalStatus.RESCHEDULE_REQUESTED)))
    @Test fun bankCannotReschedule() = assertEquals(setOf(CourierWithdrawalAction.CANCEL), CourierOperationRules.withdrawalActions(request(WithdrawalStatus.PENDING, WithdrawalMethod.BANK_TRANSFER)))
    @Test fun confirmationRequiresManagerConfirmation() { assertTrue(CourierOperationRules.withdrawalActions(request(WithdrawalStatus.AWAITING_CONFIRMATION)).isEmpty()); assertEquals(setOf(CourierWithdrawalAction.CONFIRM), CourierOperationRules.withdrawalActions(request(WithdrawalStatus.AWAITING_CONFIRMATION, manager = 1))); assertTrue(CourierOperationRules.withdrawalActions(request(WithdrawalStatus.AWAITING_CONFIRMATION, manager = 1, courier = 2)).isEmpty()) }
    @Test fun processingAndTerminalNoActions() { for (state in listOf(WithdrawalStatus.PROCESSING, WithdrawalStatus.COMPLETED, WithdrawalStatus.REJECTED, WithdrawalStatus.CANCELLED)) assertTrue(CourierOperationRules.withdrawalActions(request(state)).isEmpty()) }
    @Test fun reasonValidation() { assertFalse(CourierOperationRules.reasonValid(" ")); assertTrue(CourierOperationRules.reasonValid("test")); assertFalse(CourierOperationRules.reasonValid("a".repeat(1001))) }
    @Test fun ambiguousResponseRequiresReview() { assertTrue(CourierOperationRules.uncertain(ApiResult.Failure("network"))); assertTrue(CourierOperationRules.uncertain(ApiResult.Failure("invalid response", 200))); assertTrue(CourierOperationRules.uncertain(ApiResult.Failure("server", 500))); assertFalse(CourierOperationRules.uncertain(ApiResult.Failure("conflict", 409))) }
    @Test fun walletMappingChecksBalances() { val w = CourierWalletDto("w", "c", 1000, 200, 300, 800, 500, "USD").toDomain(); assertEquals(500L, w.availableBalance); assertTrue(runCatching { CourierWalletDto("w", "c", 1000, 200, 300, 800, 501, "USD").toDomain() }.isFailure) }
    @Test fun availableMappingRejectsBadStatusAndReward() { val date = "2026-12-14T12:00:00Z"; val row = AvailableOrderDto("id", "ORD", 2000, 500, 2, date, null, "AVAILABLE").toDomain(); assertEquals(500L, row.courierReward); assertTrue(runCatching { AvailableOrderDto("id", "ORD", 2000, 2001, 2, date, null, "AVAILABLE").toDomain() }.isFailure); assertTrue(runCatching { AvailableOrderDto("id", "ORD", 2000, 500, 2, date, null, "DELIVERED").toDomain() }.isFailure) }
    @Test fun transactionMappingChecksCurrency() { val date = "2026-12-14T12:00:00Z"; assertEquals(TransactionType.EARNING, CourierTransactionDto("t", "w", "c", "EARNING", 500, "o", "ORD", null, "reward", "USD", date).toDomain().type); assertTrue(runCatching { CourierTransactionDto("t", "w", "c", "EARNING", 500, "o", "ORD", null, "reward", "EUR", date).toDomain() }.isFailure) }
}
