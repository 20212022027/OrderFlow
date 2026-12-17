package com.orderflow.payments

import com.orderflow.users.UserRole
import com.orderflow.users.lockActiveCourier
import com.orderflow.notifications.NotificationRepository
import com.orderflow.notifications.NotificationType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import java.util.UUID
import javax.sql.DataSource

// Caller must hold the order row lock before reading or modifying financial state.
internal fun readLockedPaymentSummary(c: Connection, id: UUID): OrderPaymentSummary = c.prepareStatement("""
    SELECT o.approved_shortfall, o.payment_issue_status, o.payment_issue_reason, o.payment_decision_reason,
        (SELECT COALESCE(SUM(quantity::numeric * unit_price), 0) FROM order_items WHERE order_id=o.id) AS total,
        (SELECT COALESCE(SUM(amount),0) FROM payments WHERE order_id=o.id AND method='CASH') AS cash,
        (SELECT COALESCE(SUM(amount),0) FROM payments WHERE order_id=o.id AND method='CARD') AS card
    FROM orders o WHERE o.id=?
""".trimIndent()).use { q ->
    q.setObject(1,id); q.executeQuery().use { r ->
        check(r.next()); val cash=r.getBigDecimal("cash").longValueExact(); val card=r.getBigDecimal("card").longValueExact()
        OrderPaymentSummary(r.getBigDecimal("total").longValueExact(), Math.addExact(cash,card), cash, card,
            r.getLong("approved_shortfall"),r.getString("payment_issue_status"),r.getString("payment_issue_reason"),r.getString("payment_decision_reason"))
    }
}
internal fun recordPaymentIssueEvent(c: Connection,id: UUID, actor: UUID, action: String, reason: String,s: OrderPaymentSummary) {
    c.prepareStatement("INSERT INTO order_payment_issue_events(order_id,actor_id,action,reason,paid_amount,outstanding_amount) VALUES (?,?,?,?,?,?)").use { q ->
        q.setObject(1,id);q.setObject(2,actor);q.setString(3,action);q.setString(4,reason);q.setLong(5,s.paidAmount);q.setLong(6,s.remainingAmount);check(q.executeUpdate()==1)
    }
}
class PaymentIssueRepository(private val ds: DataSource) {
    suspend fun act(id: UUID, actor: UUID, role: UserRole, version: Long, action: String, reason: String): Boolean = withContext(Dispatchers.IO) {
        ds.connection.use { c ->
            c.autoCommit=false
            try {
                if (role == UserRole.COURIER && !c.lockActiveCourier(actor,version)) { c.rollback();return@withContext false }
                val owner = if (role == UserRole.MANAGER) "manager_id" else "courier_id"
                val order = c.prepareStatement("SELECT manager_id,courier_id,status,delivery_method FROM orders WHERE id=? AND $owner=${if (role == UserRole.MANAGER) "orderflow_scope(?)" else "?"} FOR UPDATE").use { q ->
                    q.setObject(1,id);q.setObject(2,actor);q.executeQuery().use { r ->
                        if (r.next()) listOf(r.getString("manager_id"),r.getString("courier_id"),r.getString("status"),r.getString("delivery_method")) else null
                    }
                }
                if (order == null) { c.rollback();return@withContext false }
                val s=readLockedPaymentSummary(c,id)
                if (action == "PICKUP") {
                    if (role != UserRole.MANAGER || order[3] != "SELF_PICKUP" || order[2] != "AVAILABLE" || s.remainingAmount != 0L) { c.rollback();return@withContext false }
                    c.prepareStatement("UPDATE orders SET status='DELIVERED', delivered_at=NOW(), updated_at=NOW() WHERE id=?").use { q ->q.setObject(1,id);check(q.executeUpdate()==1)}
                } else {
                    if (order[2] !in setOf("ON_THE_WAY","DELIVERED") || s.remainingAmount <= 0) { c.rollback();return@withContext false }
                    if (role == UserRole.COURIER) {
                        if (action != "OPEN" || s.paymentIssueStatus == "OPEN") { c.rollback();return@withContext false }
                        c.prepareStatement("UPDATE orders SET payment_issue_status='OPEN',payment_issue_reason=?,payment_decision_reason=NULL,updated_at=NOW() WHERE id=?").use { q ->q.setString(1,reason);q.setObject(2,id);check(q.executeUpdate()==1)}
                        NotificationRepository(ds).insertNotification(c,UUID.fromString(order[0]!!),NotificationType.SYSTEM,"Payment issue","Courier reported a short payment. Paid: ${java.math.BigDecimal.valueOf(s.paidAmount,2)} USD; outstanding: ${java.math.BigDecimal.valueOf(s.remainingAmount,2)} USD. Reason: $reason",id)
                    } else {
                        if (s.paymentIssueStatus !in setOf("OPEN","REQUIRE_FULL","REJECTED") || action == s.paymentIssueStatus || action !in setOf("ACCEPTED","REQUIRE_FULL","REJECTED") || (action == "REJECTED" && order[2] == "DELIVERED")) { c.rollback();return@withContext false }
                        c.prepareStatement("UPDATE orders SET payment_issue_status=?,payment_decision_reason=?,approved_shortfall=?,updated_at=NOW() WHERE id=?").use { q ->q.setString(1,action);q.setString(2,reason);q.setLong(3,if(action=="ACCEPTED") s.remainingAmount else 0);q.setObject(4,id);check(q.executeUpdate()==1)}
                        order[1]?.let { NotificationRepository(ds).insertNotification(c,UUID.fromString(it),NotificationType.SYSTEM,"Payment issue decision","Manager decision: $action. $reason",id) }
                    }
                    recordPaymentIssueEvent(c,id,actor,action,reason,s)
                }
                c.commit();true
            } catch (e: Exception) { c.rollback();throw e }
        }
    }
}
