package com.example.orderflow.ui.manager.operations
import com.example.orderflow.data.remote.dto.PaymentSummaryDto
import com.example.orderflow.data.remote.dto.toDomain
import com.example.orderflow.domain.model.*
import com.example.orderflow.ui.manager.dashboard.ManagerDashboardFinancialData
import com.example.orderflow.ui.courier.operations.CourierOperationRules
import org.junit.Test
import org.junit.Assert.*
class PaymentResolutionTest {
    @Test fun excessIsNotDebt() {
        val s=PaymentSummaryDto(10000,11000,0,11000,0,"OVERPAID",1000).toDomain()
        assertEquals(1000L,s.overpaidAmount); assertEquals(0L,s.remainingAmount)
    }
    @Test fun approvedShortfallDoesNotInventMoney() {
        val s=PaymentSummaryDto(10000,9000,0,9000,0,"SHORT_PAYMENT_ACCEPTED",0,1000,"ACCEPTED").toDomain()
        assertEquals(9000L,s.paidAmount);assertEquals(1000L,s.approvedShortfall)
    }
    @Test fun invalidExcessRejected() {
        assertTrue(runCatching { PaymentSummaryDto(10000,11000,0,11000,0,"PAID",1000).toDomain() }.isFailure)
    }
    @Test fun noFakeWriteOff() {
        assertTrue(runCatching { PaymentSummaryDto(10000,9000,0,9000,0,"SHORT_PAYMENT_ACCEPTED",0,1000,"OPEN").toDomain() }.isFailure)
    }
    @Test fun receivedMoneyMayExceedOutstandingButWithdrawalStillCapped() {
        val s=PaymentSummary(10000,9000,1000,9000,0,OrderPaymentStatus.PARTIALLY_PAID)
        assertEquals(1100L,ManagerOperationRules.receivedAmount("11.00",s)!!)
        assertNull(ManagerOperationRules.paymentAmount("11.00",1000))
        assertNull(ManagerOperationRules.receivedAmount("11.001",s))
        assertNull(ManagerOperationRules.receivedAmount("11.00",s.copy(remainingAmount=0)))
    }
    @Test fun dashboardExcludesExcessAndDeductsShortfall() {
        val d=ManagerDashboardFinancialData(2,20000,20000,0,20000,0,2000,2000,1000,1000)
        assertEquals(19000L,d.actualSalesReceived);assertEquals(17000L,d.expectedManagerShare);assertEquals(1f,d.paymentProgress,0.0001f)
    }

    private val delivery = OrderDetails("o", "ORD-000001", "Test", "000", "Street", emptyList(), 10000, 1000, "m", "c", OrderStatus.ON_THE_WAY, "", 0, null)
    private val reported = PaymentSummary(10000,9000,1000,9000,0,OrderPaymentStatus.PARTIALLY_PAID,paymentIssueStatus="OPEN")
    @Test fun managerDecisionButtonsMatchStatus() {
        assertTrue(ManagerOperationRules.issueActions(delivery,reported) == setOf("ACCEPTED","REQUIRE_FULL","REJECTED"))
        assertTrue(ManagerOperationRules.issueActions(delivery.copy(status=OrderStatus.DELIVERED),reported) == setOf("ACCEPTED","REQUIRE_FULL"))
        assertTrue(ManagerOperationRules.issueActions(delivery,reported.copy(paymentIssueStatus="REQUIRE_FULL")) == setOf("ACCEPTED","REJECTED"))
        assertTrue(ManagerOperationRules.issueActions(delivery,reported.copy(remainingAmount=0)).isEmpty())
    }
    @Test fun pickupActionOnlyForSettledSelfPickup() {
        val pickup=delivery.copy(deliveryMethod="SELF_PICKUP",status=OrderStatus.AVAILABLE,courierId=null,courierReward=0)
        val paid=PaymentSummary(10000,10000,0,10000,0,OrderPaymentStatus.PAID)
        assertTrue(ManagerOperationRules.issueActions(pickup,paid)==setOf("PICKUP"))
        assertTrue(ManagerOperationRules.issueActions(pickup,reported).isEmpty())
        assertTrue(ManagerOperationRules.issueActions(delivery.copy(status=OrderStatus.AVAILABLE),paid).isEmpty())
    }
    @Test fun completeHiddenWhileIssuePendingOrDataUnavailable() {
        assertTrue(CourierOperationRules.visibleOrderActions(OrderStatus.ON_THE_WAY,reported,false).isEmpty())
        assertTrue(CourierOperationRules.visibleOrderActions(OrderStatus.ON_THE_WAY,null,false).isEmpty())
        assertTrue(CourierOperationRules.visibleOrderActions(OrderStatus.ON_THE_WAY,reported.copy(paymentIssueStatus="REQUIRE_FULL"),false).isEmpty())
        assertTrue(CourierOperationRules.visibleOrderActions(OrderStatus.ON_THE_WAY,reported.copy(paymentIssueStatus=null),true).isEmpty())
    }
    @Test fun approvedPaymentRestoresCompletionButTerminalActionsHidden() {
        val approved=reported.copy(remainingAmount=0,approvedShortfall=1000,paymentStatus=OrderPaymentStatus.SHORT_PAYMENT_ACCEPTED,paymentIssueStatus="ACCEPTED")
        assertTrue(CourierOperationRules.visibleOrderActions(OrderStatus.ON_THE_WAY,approved,false)==setOf(CourierOrderAction.COMPLETE))
        assertTrue(CourierOperationRules.visibleOrderActions(OrderStatus.DELIVERED,approved,false).isEmpty())
        assertTrue(CourierOperationRules.visibleOrderActions(OrderStatus.CANCELLED,approved,false).isEmpty())
        assertTrue(CourierOperationRules.visibleOrderActions(OrderStatus.ACCEPTED,null,false)==setOf(CourierOrderAction.RELEASE,CourierOrderAction.START))
    }
}
